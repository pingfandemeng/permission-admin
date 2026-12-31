package com.example.permission.security;

import com.example.permission.common.util.JsonResponseWriter;
import com.example.permission.modules.workflow.service.TempGrantRefreshService;
import com.example.permission.security.crypto.CryptoConstants;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * JWT 认证过滤器：解析 Token → 校验 Redis 会话 → 写入 SecurityContext。
 * 注意：这里不直接返回 401，只有真正访问受保护接口时才由 EntryPoint 返回 401，
 * 这样白名单和 @PreAuthorize 的行为才一致。
 *
 * 兼容性：部分网关会覆盖/剥离 Authorization 头，因此按「Authorization → X-Token → Cookie(pm_token)」
 * 收集所有候选 Token，逐个校验，取第一个有效的。
 * 注意：不再接受查询参数 _t，避免 Token 出现在 URL、访问日志和 Referer 中。
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    /** 标记为需要强制改密的用户仅允许访问这些路径（只放行查看本人信息、改密、登出） */
    private static final Set<String> PWD_CHANGE_ALLOWED_PATHS = new HashSet<>(Arrays.asList(
            "/auth/me", "/auth/logout", "/auth/login", "/auth/captcha",
            "/system/profile/password", "/error"));

    private final JwtTokenProvider jwtTokenProvider;
    private final TokenService tokenService;
    private final JsonResponseWriter jsonWriter;
    private final TempGrantRefreshService tempGrantRefreshService;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        for (String token : resolveCandidates(request)) {
            Claims claims = jwtTokenProvider.parse(token);
            if (claims == null) {
                continue;
            }
            LoginUser loginUser = tokenService.getSession(claims.getId());
            if (loginUser == null) {
                continue;
            }
            loginUser.setToken(token);
            LoginUser refreshed = tempGrantRefreshService.refreshIfExpired(loginUser);
            if (refreshed != loginUser) {
                long remain = claims.getExpiration() == null ? 1L
                        : Math.max(1L, (claims.getExpiration().getTime() - System.currentTimeMillis()) / 1000L);
                tokenService.saveSession(claims.getId(), refreshed.getUserId(), refreshed, remain);
                loginUser = refreshed;
            }
            // 刷新会话最近活跃时间（TokenService 内部按会话 60 秒节流，不会每个请求都写 Redis）
            tokenService.touchActive(claims.getId(), claims.getExpiration() == null ? 0L
                    : Math.max(0L, (claims.getExpiration().getTime() - System.currentTimeMillis()) / 1000L));
            // authorities 来自 Redis 会话中的权限集合
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            // 强制改密：未改密前只放行获取用户信息、登出、改密等必要接口
            if (Boolean.TRUE.equals(loginUser.getNeedChangePwd()) && !isAllowedBeforePwdChange(request)) {
                writeNeedChangePwdResponse(response);
                SecurityContextHolder.clearContext();
                return;
            }
            break;
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            // 清除上下文，防止线程复用导致的身份串号
            SecurityContextHolder.clearContext();
        }
    }

    private boolean isAllowedBeforePwdChange(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        String path = uri.startsWith(contextPath) ? uri.substring(contextPath.length()) : uri;
        return PWD_CHANGE_ALLOWED_PATHS.contains(path);
    }

    private void writeNeedChangePwdResponse(HttpServletResponse response) throws IOException {
        jsonWriter.write(response, HttpServletResponse.SC_FORBIDDEN, 403, "请先修改初始密码");
    }

    /** 收集请求中所有可能携带 Token 的位置 */
    private List<String> resolveCandidates(HttpServletRequest request) {
        List<String> candidates = new ArrayList<String>(5);
        // 国密加密传输模式：CryptoFilter 解密 X-Crypto-Auth 后写入的 request attribute 优先
        Object cryptoToken = request.getAttribute(CryptoConstants.ATTR_AUTH_TOKEN);
        if (cryptoToken != null) {
            addCandidate(candidates, String.valueOf(cryptoToken), true);
        }
        addCandidate(candidates, request.getHeader("Authorization"), true);
        addCandidate(candidates, request.getHeader("X-Token"), true);
        if (request.getCookies() != null) {
            for (javax.servlet.http.Cookie cookie : request.getCookies()) {
                if ("pm_token".equals(cookie.getName())) {
                    addCandidate(candidates, cookie.getValue(), false);
                }
            }
        }
        return candidates;
    }

    private void addCandidate(List<String> candidates, String raw, boolean stripBearer) {
        if (raw == null) {
            return;
        }
        String value = raw.trim();
        if (stripBearer && value.startsWith(BEARER_PREFIX)) {
            value = value.substring(BEARER_PREFIX.length()).trim();
        }
        if (!value.isEmpty()) {
            candidates.add(value);
        }
    }
}
