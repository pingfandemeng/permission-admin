package com.example.permission.security.crypto;

import com.example.permission.common.core.R;
import com.example.permission.security.TokenService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import javax.servlet.DispatcherType;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.ServletInputStream;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.List;

/**
 * 国密接口加密过滤器（全量业务接口：请求体 + 响应体）。
 *
 * <p>不要标注 @Component / @Bean 暴露为 Servlet Filter：只由 SecurityConfig 手动构造并加入安全过滤链，
 * 避免像历史 JwtAuthenticationFilter 一样被 Spring Boot 自动注册导致重复执行。</p>
 *
 * <p>行为要点：
 * <ul>
 *   <li>mode=off / enabled=false：完全跳过；</li>
 *   <li>mode=optional：未携带任何 X-Crypto-* 头按明文放行；携带则按加密协议处理；</li>
 *   <li>mode=enforce：未携带任何 X-Crypto-* 头直接返回明文业务错误码；</li>
 *   <li>ERROR/ASYNC/FORWARD dispatch 不处理（/error 返回明文，前端按非加密信封处理）；</li>
 *   <li>所有加密协议层错误写"明文 R JSON + HTTP 400"（5008 用 413）。</li>
 * </ul>
 */
@Slf4j
public class CryptoFilter extends OncePerRequestFilter {

    private final CryptoProperties props;
    private final CryptoSessionService sessionService;
    private final Sm2CryptoService sm2;
    private final Sm4CryptoService sm4;
    private final ObjectMapper objectMapper;
    private final TokenService tokenService;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public CryptoFilter(CryptoProperties props, CryptoSessionService sessionService,
                        Sm2CryptoService sm2, Sm4CryptoService sm4, ObjectMapper objectMapper,
                        TokenService tokenService) {
        this.props = props;
        this.sessionService = sessionService;
        this.sm2 = sm2;
        this.sm4 = sm4;
        this.objectMapper = objectMapper;
        this.tokenService = tokenService;
    }

    /** ERROR dispatch 一律跳过：/error 明文处理 */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return true;
    }

    /** 当前无 SSE/Async 接口；未来如支持再单独设计 */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return true;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!isActive()) {
            chain.doFilter(request, response);
            return;
        }
        if (request.getDispatcherType() != DispatcherType.REQUEST) {
            chain.doFilter(request, response);
            return;
        }
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        String path = pathWithinApplication(request);
        if (isExcluded(path)) {
            chain.doFilter(request, response);
            return;
        }

        boolean anyCryptoHeader = hasAnyCryptoHeader(request);
        if (!anyCryptoHeader) {
            if (props.isEnforce()) {
                writePlainError(request, response, CryptoErrorCode.SESSION_EXPIRED, 400, null);
                return;
            }
            chain.doFilter(request, response);
            return;
        }

        // ---------- 1. 头格式校验 ----------
        String version = request.getHeader(CryptoConstants.HDR_VERSION);
        String alg = request.getHeader(CryptoConstants.HDR_ALG);
        String sessionId = request.getHeader(CryptoConstants.HDR_SESSION);
        String timestampStr = request.getHeader(CryptoConstants.HDR_TIMESTAMP);
        String nonce = request.getHeader(CryptoConstants.HDR_NONCE);
        String sign = request.getHeader(CryptoConstants.HDR_SIGN);
        String authHeader = request.getHeader(CryptoConstants.HDR_AUTH);

        if (!CryptoConstants.PROTOCOL_VERSION.equals(version) || !CryptoConstants.ALGORITHM.equals(alg)) {
            writePlainError(request, response, CryptoErrorCode.UNSUPPORTED_ALG, 400, sessionId);
            return;
        }
        if (isBlank(sessionId) || sessionId.length() != 64 || !CryptoUtils.isHex(sessionId)
                || isBlank(timestampStr) || nonce == null || nonce.length() != 32 || !CryptoUtils.isHex(nonce)
                || sign == null || sign.length() != 64 || !CryptoUtils.isHex(sign)) {
            writePlainError(request, response, CryptoErrorCode.HANDSHAKE_INVALID, 400, sessionId);
            return;
        }
        sessionId = sessionId.toLowerCase();
        nonce = nonce.toLowerCase();
        long timestamp;
        try {
            timestamp = Long.parseLong(timestampStr.trim());
        } catch (NumberFormatException e) {
            writePlainError(request, response, CryptoErrorCode.HANDSHAKE_INVALID, 400, sessionId);
            return;
        }

        // 强制加密 Token 时，拒绝明文 Token 头（防旧客户端降级）；仅检查显式头，不误伤残留 Cookie。
        // 注意：只看"本系统签发且仍在有效期内的 JWT"（形如 header.payload.signature，可被本服务验签）。
        // 公网发布网关会为分享链路注入平台站点令牌 `Authorization: Bearer sit_xxx`（非本系统 JWT），
        // 不能一见 Authorization 头就抛 5009；非本系统 Token 一律忽略，继续按加密协议处理。
        if (props.isEnforce() && props.isEncryptToken() && !props.isAllowPlaintextToken()) {
            if (isOurToken(request.getHeader("Authorization")) || isOurToken(request.getHeader("X-Token"))) {
                writePlainError(request, response, CryptoErrorCode.TOKEN_REQUIRED, 400, sessionId);
                return;
            }
        }

        // ---------- 2. 会话 ----------
        CryptoSession session = sessionService.getSession(sessionId);
        if (session == null) {
            writePlainError(request, response, CryptoErrorCode.SESSION_EXPIRED, 400, sessionId);
            return;
        }

        // ---------- 3. 时间戳窗口 ----------
        if (Math.abs(System.currentTimeMillis() - timestamp) > props.getTimestampSkewSeconds() * 1000L) {
            writePlainError(request, response, CryptoErrorCode.TIMESTAMP_INVALID, 400, sessionId);
            return;
        }

        // ---------- 4. 读取请求体（限长） ----------
        long maxBody = props.getMaxBodySize().toBytes();
        if (request.getContentLengthLong() > maxBody) {
            writePlainError(request, response, CryptoErrorCode.PAYLOAD_TOO_LARGE, 413, sessionId);
            return;
        }
        byte[] rawBody = readBodyLimited(request, maxBody);
        if (rawBody == null) {
            writePlainError(request, response, CryptoErrorCode.PAYLOAD_TOO_LARGE, 413, sessionId);
            return;
        }

        // ---------- 5. 信封解析 ----------
        String ivBase64 = "";
        byte[] ivBytes = null;
        byte[] cipherBytes = null;
        String ciphertextDigest;
        if (rawBody.length > 0) {
            JsonNode node;
            try {
                node = objectMapper.readTree(rawBody);
            } catch (Exception e) {
                writePlainError(request, response, CryptoErrorCode.HANDSHAKE_INVALID, 400, sessionId);
                return;
            }
            String iv = node.path("iv").isTextual() ? node.path("iv").asText() : null;
            String ciphertext = node.path("ciphertext").isTextual() ? node.path("ciphertext").asText() : null;
            if (iv == null || ciphertext == null) {
                writePlainError(request, response, CryptoErrorCode.HANDSHAKE_INVALID, 400, sessionId);
                return;
            }
            try {
                ivBytes = CryptoUtils.base64ToBytes(iv);
                cipherBytes = CryptoUtils.base64ToBytes(ciphertext);
            } catch (Exception e) {
                writePlainError(request, response, CryptoErrorCode.HANDSHAKE_INVALID, 400, sessionId);
                return;
            }
            if (ivBytes.length != 16 || cipherBytes.length == 0 || (cipherBytes.length & 0x0F) != 0) {
                writePlainError(request, response, CryptoErrorCode.HANDSHAKE_INVALID, 400, sessionId);
                return;
            }
            ivBase64 = iv;
            ciphertextDigest = Sm3Kdf.sm3Hex(cipherBytes);
        } else {
            ciphertextDigest = CryptoConstants.SM3_EMPTY_HEX;
        }

        // ---------- 6. 请求 HMAC ----------
        byte[] authBytes = null;
        String authDigest;
        if (authHeader != null && !authHeader.trim().isEmpty()) {
            try {
                authBytes = CryptoUtils.base64ToBytes(authHeader.trim());
            } catch (Exception e) {
                writePlainError(request, response, CryptoErrorCode.HANDSHAKE_INVALID, 400, sessionId);
                return;
            }
            if (authBytes.length < 32) {
                writePlainError(request, response, CryptoErrorCode.HANDSHAKE_INVALID, 400, sessionId);
                return;
            }
            authDigest = Sm3Kdf.sm3Hex(authBytes);
        } else {
            authDigest = CryptoConstants.AUTH_DIGEST_ABSENT;
        }

        String rawQuery = request.getQueryString() == null ? "" : request.getQueryString();
        String canonical = requestCanonical(request.getMethod(), request.getRequestURI(), rawQuery,
                sessionId, String.valueOf(timestamp), nonce, ivBase64, ciphertextDigest, authDigest);
        String expectedSign = Sm3Kdf.hmacSm3Hex(CryptoUtils.hexToBytes(session.getMacKeyHex()), canonical);
        if (!CryptoUtils.constantTimeEqualsHex(expectedSign, sign)) {
            writePlainError(request, response, CryptoErrorCode.SIGN_INVALID, 400, sessionId);
            return;
        }

        // ---------- 7. nonce 防重放（验签通过后才写，避免未认证请求污染存储） ----------
        if (!sessionService.markNonce(sessionId, nonce)) {
            writePlainError(request, response, CryptoErrorCode.REPLAY, 400, sessionId);
            return;
        }

        // ---------- 8. 解密 Token ----------
        byte[] encKey = CryptoUtils.hexToBytes(session.getEncKeyHex());
        byte[] macKey = CryptoUtils.hexToBytes(session.getMacKeyHex());
        String authToken = null;
        if (authBytes != null) {
            try {
                byte[] iv = Arrays.copyOfRange(authBytes, 0, 16);
                byte[] ct = Arrays.copyOfRange(authBytes, 16, authBytes.length);
                byte[] plain = sm4.decrypt(ct, encKey, iv);
                authToken = new String(plain, StandardCharsets.UTF_8);
                if (authToken.isEmpty()) {
                    throw new IllegalStateException("空 token");
                }
            } catch (Exception e) {
                writePlainError(request, response, CryptoErrorCode.DECRYPT_FAILED, 400, sessionId);
                return;
            }
            request.setAttribute(CryptoConstants.ATTR_AUTH_TOKEN, authToken);
        }

        // ---------- 9. 解密请求体 ----------
        HttpServletRequest requestToUse = request;
        if (cipherBytes != null) {
            byte[] plain;
            try {
                plain = sm4.decrypt(cipherBytes, encKey, ivBytes);
                objectMapper.readTree(plain);
            } catch (Exception e) {
                writePlainError(request, response, CryptoErrorCode.DECRYPT_FAILED, 400, sessionId);
                return;
            }
            requestToUse = new CryptoRequestWrapper(request, plain);
        }

        CryptoContext context = new CryptoContext(sessionId, session.getEncKeyHex(), session.getMacKeyHex(),
                session.getSignKeyId(), props.isEncryptToken());
        requestToUse.setAttribute(CryptoConstants.ATTR_CONTEXT, context);

        // ---------- 10. 执行业务并加密响应 ----------
        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(requestToUse, responseWrapper);
        } catch (Exception e) {
            // 未处理异常交给容器走 ERROR dispatch（/error 明文）；不要加密半截响应
            log.warn("[crypto] {} {} 业务处理异常: {}", request.getMethod(), path, e.getMessage());
            if (e instanceof ServletException) {
                throw (ServletException) e;
            }
            if (e instanceof IOException) {
                throw (IOException) e;
            }
            throw new ServletException(e);
        }

        byte[] respBody = responseWrapper.getContentAsByteArray();
        String respContentType = responseWrapper.getContentType();
        boolean jsonResponse = respContentType != null && respContentType.toLowerCase().contains("json");
        if (respBody.length == 0 || !jsonResponse) {
            // 空响应/非 JSON（如流式、文件）不加密，原样回写
            responseWrapper.copyBodyToResponse();
            return;
        }

        try {
            long respTimestamp = System.currentTimeMillis();
            String respNonce = CryptoUtils.bytesToHex(CryptoUtils.randomBytes(16));
            byte[] respIv = CryptoUtils.randomBytes(16);
            byte[] respCipher = sm4.encrypt(respBody, encKey, respIv);
            String respIvBase64 = CryptoUtils.bytesToBase64(respIv);
            String respCipherDigest = Sm3Kdf.sm3Hex(respCipher);
            int status = responseWrapper.getStatus();
            String respCanonical = responseCanonical(status, sessionId, String.valueOf(respTimestamp), respNonce,
                    respIvBase64, respCipherDigest);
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
        } catch (Exception e) {
            log.error("[crypto] {} {} 响应加密失败", request.getMethod(), path, e);
            if (!response.isCommitted()) {
                response.reset();
                writePlainError(request, response, CryptoErrorCode.DECRYPT_FAILED, 500, sessionId);
            }
        }
    }

    // ---------------- canonical string ----------------

    static String requestCanonical(String method, String requestUri, String rawQuery, String sessionId,
                                   String timestamp, String nonce, String ivBase64,
                                   String ciphertextDigest, String authDigest) {
        return CryptoConstants.CANON_REQUEST + "\n"
                + method.toUpperCase() + "\n"
                + requestUri + "\n"
                + rawQuery + "\n"
                + sessionId + "\n"
                + timestamp + "\n"
                + nonce + "\n"
                + ivBase64 + "\n"
                + ciphertextDigest + "\n"
                + authDigest;
    }

    static String responseCanonical(int status, String sessionId, String timestamp, String nonce,
                                    String ivBase64, String ciphertextDigest) {
        return CryptoConstants.CANON_RESPONSE + "\n"
                + status + "\n"
                + sessionId + "\n"
                + timestamp + "\n"
                + nonce + "\n"
                + ivBase64 + "\n"
                + ciphertextDigest;
    }

    // ---------------- 工具方法 ----------------

    private boolean isActive() {
        return !props.isOff() && sm2.isAvailable();
    }

    /**
     * 去掉 context-path 的应用内路径。
     * 不用 requestURI - contextPath 切片：Security 过滤链阶段 contextPath 可能为空，
     * 切片会把 "/api/auth/captcha" 原样当成路径，导致 excludePaths 全部失配。
     */
    private String pathWithinApplication(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        String pathInfo = request.getPathInfo();
        if (servletPath == null) {
            servletPath = "";
        }
        String path = (pathInfo == null ? servletPath : servletPath + pathInfo);
        if (path.isEmpty()) {
            String uri = request.getRequestURI();
            String ctx = request.getContextPath();
            if (ctx != null && !ctx.isEmpty() && uri != null && uri.startsWith(ctx)) {
                return uri.substring(ctx.length());
            }
            return uri == null ? "" : uri;
        }
        return path;
    }

    private boolean isExcluded(String path) {
        List<String> excludePaths = props.getExcludePaths();
        if (excludePaths == null || excludePaths.isEmpty()) {
            return false;
        }
        for (String pattern : excludePaths) {
            if (pattern != null && pathMatcher.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyCryptoHeader(HttpServletRequest request) {
        Enumeration<String> names = request.getHeaderNames();
        if (names != null) {
            while (names.hasMoreElements()) {
                String name = names.nextElement();
                if (name != null && name.length() > 9 && name.regionMatches(true, 0, "x-crypto-", 0, 9)) {
                    return true;
                }
            }
        }
        return false;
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

    private void writePlainError(HttpServletRequest request, HttpServletResponse response,
                                 CryptoErrorCode code, int httpStatus, String sessionId) throws IOException {
        log.warn("[crypto] {} {} -> {} ({}){}", request.getMethod(), pathWithinApplication(request),
                code.getCode(), code.name(), sessionId == null ? "" : " sid=" + shortId(sessionId));
        if (response.isCommitted()) {
            return;
        }
        byte[] body = objectMapper.writeValueAsBytes(R.fail(code.getCode(), code.getMessage()));
        response.setStatus(httpStatus);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Cache-Control", "no-store");
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
        response.getOutputStream().flush();
    }

    private static String shortId(String sessionId) {
        return sessionId.length() > 8 ? sessionId.substring(0, 8) : sessionId;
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
