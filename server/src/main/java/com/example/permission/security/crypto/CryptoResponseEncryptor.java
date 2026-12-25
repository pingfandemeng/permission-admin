package com.example.permission.security.crypto;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.util.ContentCachingResponseWrapper;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 响应加密器：JSON 响应统一加密为 {iv, ciphertext} 信封 + X-Crypto-* 响应头；
 * 空响应/非 JSON（流式、文件）原样回写不加密。
 */
@Component
@RequiredArgsConstructor
public class CryptoResponseEncryptor {

    private final Sm4CryptoService sm4;
    private final ObjectMapper objectMapper;

    /**
     * @return true=已加密写出；false=原样透传（空 body / 非 JSON）
     */
    public boolean writeEncrypted(HttpServletResponse response, ContentCachingResponseWrapper wrapper,
                                  String sessionId, byte[] encKey, byte[] macKey) throws IOException {
        byte[] respBody = wrapper.getContentAsByteArray();
        String contentType = wrapper.getContentType();
        boolean jsonResponse = contentType != null && contentType.toLowerCase().contains("json");
        if (respBody.length == 0 || !jsonResponse) {
            wrapper.copyBodyToResponse();
            return false;
        }

        long respTimestamp = System.currentTimeMillis();
        String respNonce = CryptoUtils.bytesToHex(CryptoUtils.randomBytes(16));
        byte[] respIv = CryptoUtils.randomBytes(16);
        byte[] respCipher = sm4.encrypt(respBody, encKey, respIv);
        String respIvBase64 = CryptoUtils.bytesToBase64(respIv);
        String respCipherDigest = Sm3Kdf.sm3Hex(respCipher);
        int status = wrapper.getStatus();
        String respCanonical = CryptoCanonical.response(status, sessionId, String.valueOf(respTimestamp),
                respNonce, respIvBase64, respCipherDigest);
        String respSign = Sm3Kdf.hmacSm3Hex(macKey, respCanonical);

        CryptoEnvelope envelope = new CryptoEnvelope(respIvBase64, CryptoUtils.bytesToBase64(respCipher));
        byte[] out = objectMapper.writeValueAsBytes(envelope);

        response.setStatus(status);
        response.setHeader(CryptoConstants.HDR_VERSION, CryptoConstants.PROTOCOL_VERSION);
        response.setHeader(CryptoConstants.HDR_SESSION, sessionId);
        response.setHeader(CryptoConstants.HDR_TIMESTAMP, String.valueOf(respTimestamp));
        response.setHeader(CryptoConstants.HDR_NONCE, respNonce);
        response.setHeader(CryptoConstants.HDR_SIGN, respSign);
        response.setHeader(CryptoConstants.HDR_ALG, CryptoConstants.ALGORITHM);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentLength(out.length);
        response.getOutputStream().write(out);
        response.getOutputStream().flush();
        return true;
    }
}
