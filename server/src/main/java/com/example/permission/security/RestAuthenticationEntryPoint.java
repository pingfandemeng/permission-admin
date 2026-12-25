package com.example.permission.security;

import com.example.permission.common.util.JsonResponseWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 未认证处理：返回 401 JSON（不重定向登录页，前后端分离）
 */
@Component
@RequiredArgsConstructor
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final JsonResponseWriter jsonWriter;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        jsonWriter.write(response, HttpServletResponse.SC_UNAUTHORIZED, 401, "未登录或登录已过期，请重新登录");
    }
}
