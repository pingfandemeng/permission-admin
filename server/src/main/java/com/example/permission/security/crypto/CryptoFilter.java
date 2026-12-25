package com.example.permission.security.crypto;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import javax.servlet.DispatcherType;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Enumeration;
import java.util.List;

/**
 * 国密接口加密过滤器（全量业务接口：请求体 + 响应体）。
 *
 * <p>不要标注 @Component / @Bean 暴露为 Servlet Filter：只由 SecurityConfig 手动构造并加入安全过滤链，
 * 避免像历史 JwtAuthenticationFilter 一样被 Spring Boot 自动注册导致重复执行。</p>
 *
 * <p>本类只做流程编排，具体职责分工：
 * <ul>
 *   <li>{@link CryptoRequestVerifier}：头格式/会话/时间戳/验签/防重放校验；</li>
 *   <li>{@link CryptoBodyCodec}：信封解析与 Token/请求体解密；</li>
 *   <li>{@link CryptoResponseEncryptor}：响应加密；</li>
 *   <li>{@link CryptoErrorWriter}：协议错误明文写出。</li>
 * </ul>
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
    private final Sm2CryptoService sm2;
    private final CryptoRequestVerifier verifier;
    private final CryptoBodyCodec bodyCodec;
    private final CryptoResponseEncryptor responseEncryptor;
    private final CryptoErrorWriter errorWriter;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public CryptoFilter(CryptoProperties props, Sm2CryptoService sm2,
                        CryptoRequestVerifier verifier, CryptoBodyCodec bodyCodec,
                        CryptoResponseEncryptor responseEncryptor, CryptoErrorWriter errorWriter) {
        this.props = props;
        this.sm2 = sm2;
        this.verifier = verifier;
        this.bodyCodec = bodyCodec;
        this.responseEncryptor = responseEncryptor;
        this.errorWriter = errorWriter;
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
        if (!isActive() || request.getDispatcherType() != DispatcherType.REQUEST
                || HttpMethod.OPTIONS.matches(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        String path = pathWithinApplication(request);
        if (isExcluded(path)) {
            chain.doFilter(request, response);
            return;
        }
        if (!hasAnyCryptoHeader(request)) {
            if (props.isEnforce()) {
                errorWriter.write(request, response, CryptoErrorCode.SESSION_EXPIRED, 400, null);
            } else {
                chain.doFilter(request, response);
            }
            return;
        }

        try {
            CryptoRequestVerifier.VerifiedRequest vr = verifier.verify(request);

            // ---------- 解密 Token ----------
            if (vr.authBytes != null) {
                String authToken = bodyCodec.decryptToken(vr.authBytes, vr.encKey);
                request.setAttribute(CryptoConstants.ATTR_AUTH_TOKEN, authToken);
            }

            // ---------- 解密请求体 ----------
            HttpServletRequest requestToUse = request;
            if (vr.envelope.cipherBytes != null) {
                byte[] plain = bodyCodec.decryptBody(vr.envelope.cipherBytes, vr.envelope.ivBytes, vr.encKey);
                requestToUse = new CryptoRequestWrapper(request, plain);
            }

            CryptoContext context = new CryptoContext(vr.sessionId, vr.session.getEncKeyHex(),
                    vr.session.getMacKeyHex(), vr.session.getSignKeyId(), props.isEncryptToken());
            requestToUse.setAttribute(CryptoConstants.ATTR_CONTEXT, context);

            // ---------- 执行业务并加密响应 ----------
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

            try {
                responseEncryptor.writeEncrypted(response, responseWrapper, vr.sessionId, vr.encKey, vr.macKey);
            } catch (Exception e) {
                log.error("[crypto] {} {} 响应加密失败", request.getMethod(), path, e);
                if (!response.isCommitted()) {
                    response.reset();
                    errorWriter.write(request, response, CryptoErrorCode.DECRYPT_FAILED, 500, vr.sessionId);
                }
            }
        } catch (CryptoProtocolException e) {
            // 日志定位用原始 sessionId 头（可能未通过校验）
            errorWriter.write(request, response, e.getCode(), e.getHttpStatus(),
                    request.getHeader(CryptoConstants.HDR_SESSION));
        }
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
}
