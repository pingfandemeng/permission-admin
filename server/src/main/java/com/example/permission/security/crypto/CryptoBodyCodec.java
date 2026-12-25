package com.example.permission.security.crypto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * 加密信封编解码：请求信封解析、Token 解密、请求体解密。
 * 只做"字节与格式"层面的工作，会话/时间戳/签名校验在 {@link CryptoRequestVerifier}。
 */
@Component
@RequiredArgsConstructor
public class CryptoBodyCodec {

    private final ObjectMapper objectMapper;
    private final Sm4CryptoService sm4;

    /** 解析后的请求信封（无 body 时各字段为空） */
    public static class ParsedEnvelope {
        public static final ParsedEnvelope EMPTY =
                new ParsedEnvelope("", null, null, CryptoConstants.SM3_EMPTY_HEX);

        /** 信封 iv 的原始 Base64 字符串（参与签名） */
        public final String ivBase64;
        /** 解码后的 IV（16 字节）；无 body 为 null */
        public final byte[] ivBytes;
        /** 解码后的密文；无 body 为 null */
        public final byte[] cipherBytes;
        /** SM3(密文字节) 小写 hex；无 body 为 SM3(空字节) */
        public final String ciphertextDigest;

        ParsedEnvelope(String ivBase64, byte[] ivBytes, byte[] cipherBytes, String ciphertextDigest) {
            this.ivBase64 = ivBase64;
            this.ivBytes = ivBytes;
            this.cipherBytes = cipherBytes;
            this.ciphertextDigest = ciphertextDigest;
        }
    }

    /**
     * 解析 {iv, ciphertext} 信封（rawBody 非空时）；任何格式错误按 HANDSHAKE_INVALID 处理。
     */
    public ParsedEnvelope parseEnvelope(byte[] rawBody) {
        if (rawBody == null || rawBody.length == 0) {
            return ParsedEnvelope.EMPTY;
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(rawBody);
        } catch (Exception e) {
            throw new CryptoProtocolException(CryptoErrorCode.HANDSHAKE_INVALID, 400);
        }
        String iv = node.path("iv").isTextual() ? node.path("iv").asText() : null;
        String ciphertext = node.path("ciphertext").isTextual() ? node.path("ciphertext").asText() : null;
        if (iv == null || ciphertext == null) {
            throw new CryptoProtocolException(CryptoErrorCode.HANDSHAKE_INVALID, 400);
        }
        byte[] ivBytes;
        byte[] cipherBytes;
        try {
            ivBytes = CryptoUtils.base64ToBytes(iv);
            cipherBytes = CryptoUtils.base64ToBytes(ciphertext);
        } catch (Exception e) {
            throw new CryptoProtocolException(CryptoErrorCode.HANDSHAKE_INVALID, 400);
        }
        if (ivBytes.length != 16 || cipherBytes.length == 0 || (cipherBytes.length & 0x0F) != 0) {
            throw new CryptoProtocolException(CryptoErrorCode.HANDSHAKE_INVALID, 400);
        }
        return new ParsedEnvelope(iv, ivBytes, cipherBytes, Sm3Kdf.sm3Hex(cipherBytes));
    }

    /** 解析 X-Crypto-Auth 头：Base64 解码 + 最小长度校验；头缺失/空白返回 null */
    public byte[] parseAuth(String authHeader) {
        if (authHeader == null || authHeader.trim().isEmpty()) {
            return null;
        }
        byte[] authBytes;
        try {
            authBytes = CryptoUtils.base64ToBytes(authHeader.trim());
        } catch (Exception e) {
            throw new CryptoProtocolException(CryptoErrorCode.HANDSHAKE_INVALID, 400);
        }
        if (authBytes.length < 32) {
            throw new CryptoProtocolException(CryptoErrorCode.HANDSHAKE_INVALID, 400);
        }
        return authBytes;
    }

    /** 解密 X-Crypto-Auth（IV 16B + SM4 密文）得到 JWT；失败按 DECRYPT_FAILED 处理 */
    public String decryptToken(byte[] authBytes, byte[] encKey) {
        try {
            byte[] iv = Arrays.copyOfRange(authBytes, 0, 16);
            byte[] ct = Arrays.copyOfRange(authBytes, 16, authBytes.length);
            byte[] plain = sm4.decrypt(ct, encKey, iv);
            String token = new String(plain, StandardCharsets.UTF_8);
            if (token.isEmpty()) {
                throw new IllegalStateException("空 token");
            }
            return token;
        } catch (Exception e) {
            throw new CryptoProtocolException(CryptoErrorCode.DECRYPT_FAILED, 400);
        }
    }

    /** 解密请求体并校验为合法 JSON；失败按 DECRYPT_FAILED 处理 */
    public byte[] decryptBody(byte[] cipherBytes, byte[] ivBytes, byte[] encKey) {
        try {
            byte[] plain = sm4.decrypt(cipherBytes, encKey, ivBytes);
            objectMapper.readTree(plain);
            return plain;
        } catch (Exception e) {
            throw new CryptoProtocolException(CryptoErrorCode.DECRYPT_FAILED, 400);
        }
    }
}
