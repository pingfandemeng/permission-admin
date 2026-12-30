package com.example.permission.security;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 强制改密闸门：未改初始密码时，只允许查看本人信息、修改密码和登出。
 */
@Component
@RequiredArgsConstructor
public class NeedChangePwdFilter extends OncePerRequestFilter {

    private final UserMapper userMapper;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || loginUser.getUserId() == null || allowed(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        SysUser user = userMapper.selectById(loginUser.getUserId());
        if (!needChangePwd(user)) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(R.fail(403, "请先修改初始密码")));
    }

    private boolean needChangePwd(SysUser user) {
        if (user == null) {
            return false;
        }
        if (Constants.SUPER_ADMIN_ID.equals(user.getId()) || "admin".equalsIgnoreCase(user.getUsername())) {
            return false;
        }
        return Integer.valueOf(1).equals(user.getNeedChangePwd());
    }

    private boolean allowed(HttpServletRequest request) {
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
}
