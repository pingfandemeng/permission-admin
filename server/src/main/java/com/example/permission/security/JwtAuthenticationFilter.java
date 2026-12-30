package com.example.permission.security;

import com.example.permission.common.core.R;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * JWT 认证过滤器：解析 Token → 校验 Redis 会话 → 写入 SecurityContext。
 * 注意：这里不直接返回 401，只有真正访问受保护接口时才由 EntryPoint 返回 401，
 * 这样白名单和 @PreAuthorize 的行为才一致。
 *
 * 兼容性：部分网关会覆盖/剥离 Authorization 头，因此按「Authorization → X-Token → Cookie(pm_token)」
 * 收集所有候选 Token，逐个校验，取第一个有效的。
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;
    private final TokenService tokenService;
    private final ObjectMapper objectMapper;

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
            // authorities 来自 Redis 会话中的权限集合
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            // 强制改密标记在登录时写入 Redis 会话，这里直接读取，不再查库
            if (Boolean.TRUE.equals(loginUser.getNeedChangePwd()) && !allowedBeforePasswordChange(request)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.getWriter().write(objectMapper.writeValueAsString(R.fail(403, "请先修改初始密码")));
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

    private boolean allowedBeforePasswordChange(HttpServletRequest request) {
        String path = request.getServletPath();
        String method = request.getMethod();
        if ("GET".equalsIgnoreCase(method) && "/auth/me".equals(path)) {
            return true;
        }
        if ("POST".equalsIgnoreCase(method) && "/auth/logout".equals(path)) {
            return true;
        }
        return "PUT".equalsIgnoreCase(method) && "/system/profile/password".equals(path);
    }

    /** 收集请求中所有可能携带 Token 的位置 */
    private List<String> resolveCandidates(HttpServletRequest request) {
        List<String> candidates = new ArrayList<String>(4);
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
