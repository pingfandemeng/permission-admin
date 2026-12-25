package com.example.permission.security.crypto;

import com.example.permission.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.servlet.ServletInputStream;
import javax.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * 加密请求校验器：头格式 → 明文 Token 降级检查 → 会话 → 时间戳窗口 → 限长读体 →
 * 信封/Token 解析 → 请求 HMAC 验签 → nonce 防重放。
 * 校验失败抛 {@link CryptoProtocolException}，由 CryptoFilter 统一写出明文错误。
 */
@Component
@RequiredArgsConstructor
public class CryptoRequestVerifier {

    private final CryptoProperties props;
    private final CryptoSessionService sessionService;
    private final CryptoBodyCodec bodyCodec;
    private final TokenService tokenService;

    /** 校验通过后的请求要素（解密所需的密钥与密文） */
    public static class VerifiedRequest {
        public final String sessionId;
        public final CryptoSession session;
        public final byte[] encKey;
        public final byte[] macKey;
        /** X-Crypto-Auth 解码后的字节；缺失为 null */
        public final byte[] authBytes;
        /** 请求信封解析结果；无 body 为 EMPTY */
        public final CryptoBodyCodec.ParsedEnvelope envelope;

        VerifiedRequest(String sessionId, CryptoSession session, byte[] encKey, byte[] macKey,
                        byte[] authBytes, CryptoBodyCodec.ParsedEnvelope envelope) {
            this.sessionId = sessionId;
            this.session = session;
            this.encKey = encKey;
            this.macKey = macKey;
            this.authBytes = authBytes;
            this.envelope = envelope;
        }
    }

    public VerifiedRequest verify(HttpServletRequest request) throws IOException {
        // ---------- 1. 头格式校验 ----------
        String version = request.getHeader(CryptoConstants.HDR_VERSION);
        String alg = request.getHeader(CryptoConstants.HDR_ALG);
        String sessionId = request.getHeader(CryptoConstants.HDR_SESSION);
        String timestampStr = request.getHeader(CryptoConstants.HDR_TIMESTAMP);
        String nonce = request.getHeader(CryptoConstants.HDR_NONCE);
        String sign = request.getHeader(CryptoConstants.HDR_SIGN);
        String authHeader = request.getHeader(CryptoConstants.HDR_AUTH);

        if (!CryptoConstants.PROTOCOL_VERSION.equals(version) || !CryptoConstants.ALGORITHM.equals(alg)) {
            throw new CryptoProtocolException(CryptoErrorCode.UNSUPPORTED_ALG, 400);
        }
        if (isBlank(sessionId) || sessionId.length() != 64 || !CryptoUtils.isHex(sessionId)
                || isBlank(timestampStr) || nonce == null || nonce.length() != 32 || !CryptoUtils.isHex(nonce)
                || sign == null || sign.length() != 64 || !CryptoUtils.isHex(sign)) {
            throw new CryptoProtocolException(CryptoErrorCode.HANDSHAKE_INVALID, 400);
        }
        sessionId = sessionId.toLowerCase();
        nonce = nonce.toLowerCase();
        long timestamp;
        try {
            timestamp = Long.parseLong(timestampStr.trim());
        } catch (NumberFormatException e) {
            throw new CryptoProtocolException(CryptoErrorCode.HANDSHAKE_INVALID, 400);
        }

        // 强制加密 Token 时，拒绝明文 Token 头（防旧客户端降级）；仅检查显式头，不误伤残留 Cookie。
        // 注意：只看"本系统签发且仍在有效期内的 JWT"（可被本服务验签）；
        // 公网发布网关会为分享链路注入平台站点令牌 `Authorization: Bearer sit_xxx`（非本系统 JWT），
        // 不能一见 Authorization 头就抛 5009；非本系统 Token 一律忽略，继续按加密协议处理。
        if (props.isEnforce() && props.isEncryptToken() && !props.isAllowPlaintextToken()) {
            if (isOurToken(request.getHeader("Authorization")) || isOurToken(request.getHeader("X-Token"))) {
                throw new CryptoProtocolException(CryptoErrorCode.TOKEN_REQUIRED, 400);
            }
        }

        // ---------- 2. 会话 ----------
        CryptoSession session = sessionService.getSession(sessionId);
        if (session == null) {
            throw new CryptoProtocolException(CryptoErrorCode.SESSION_EXPIRED, 400);
        }

        // ---------- 3. 时间戳窗口 ----------
        if (Math.abs(System.currentTimeMillis() - timestamp) > props.getTimestampSkewSeconds() * 1000L) {
            throw new CryptoProtocolException(CryptoErrorCode.TIMESTAMP_INVALID, 400);
        }

        // ---------- 4. 读取请求体（限长） ----------
        long maxBody = props.getMaxBodySize().toBytes();
        if (request.getContentLengthLong() > maxBody) {
            throw new CryptoProtocolException(CryptoErrorCode.PAYLOAD_TOO_LARGE, 413);
        }
        byte[] rawBody = readBodyLimited(request, maxBody);
        if (rawBody == null) {
            throw new CryptoProtocolException(CryptoErrorCode.PAYLOAD_TOO_LARGE, 413);
        }

        // ---------- 5. 信封与 Token 解析 ----------
        CryptoBodyCodec.ParsedEnvelope envelope = bodyCodec.parseEnvelope(rawBody);
        byte[] authBytes = bodyCodec.parseAuth(authHeader);
        String authDigest = authBytes == null
                ? CryptoConstants.AUTH_DIGEST_ABSENT : Sm3Kdf.sm3Hex(authBytes);

        // ---------- 6. 请求 HMAC ----------
        String rawQuery = request.getQueryString() == null ? "" : request.getQueryString();
        String canonical = CryptoCanonical.request(request.getMethod(), request.getRequestURI(), rawQuery,
                sessionId, String.valueOf(timestamp), nonce, envelope.ivBase64,
                envelope.ciphertextDigest, authDigest);
        String expectedSign = Sm3Kdf.hmacSm3Hex(CryptoUtils.hexToBytes(session.getMacKeyHex()), canonical);
        if (!CryptoUtils.constantTimeEqualsHex(expectedSign, sign)) {
            throw new CryptoProtocolException(CryptoErrorCode.SIGN_INVALID, 400);
        }

        // ---------- 7. nonce 防重放（验签通过后才写，避免未认证请求污染存储） ----------
        if (!sessionService.markNonce(sessionId, nonce)) {
            throw new CryptoProtocolException(CryptoErrorCode.REPLAY, 400);
        }

        return new VerifiedRequest(sessionId, session,
                CryptoUtils.hexToBytes(session.getEncKeyHex()),
                CryptoUtils.hexToBytes(session.getMacKeyHex()),
                authBytes, envelope);
    }

    /** 读取请求体，超过上限返回 null */
    private byte[] readBodyLimited(HttpServletRequest request, long maxBytes) throws IOException {
        ServletInputStream in = request.getInputStream();
        if (in == null) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > maxBytes) {
                return null;
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /**
     * 判断明文 Token 头里是否是"本系统签发的有效 JWT"（Authorization: Bearer <jwt> / X-Token: <jwt>）。
     * <p>仅当客户端 / 旧版本客户端真的拿出我们签的 JWT 走明文头时才判定 5009；
     * 网关注入的第三方令牌（如 `Bearer sit_xxx`）或任意无关字符串不触发误伤。</p>
     */
    private boolean isOurToken(String header) {
        if (header == null || header.isEmpty()) {
            return false;
        }
        String value = header.trim();
        if (value.length() > 7 && value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            value = value.substring(7).trim();
        }
        if (value.isEmpty()) {
            return false;
        }
        return tokenService != null && tokenService.isValidToken(value);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
