package com.example.permission.common.util;

import com.example.permission.common.core.R;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 统一 JSON 响应写出：安全EntryPoint/DeniedHandler、JWT 过滤器、加密错误等场景复用，
 * 避免各处手写 status/contentType/encoding 三件套。
 */
@Component
@RequiredArgsConstructor
public class JsonResponseWriter {

    private final ObjectMapper objectMapper;

    /** 写出 R JSON；response 已提交则静默跳过 */
    public void write(HttpServletResponse response, int httpStatus, R<?> body) throws IOException {
        write(response, httpStatus, body, false);
    }

    public void write(HttpServletResponse response, int httpStatus, int code, String msg) throws IOException {
        write(response, httpStatus, R.fail(code, msg), false);
    }

    /** 写出 R JSON，可选禁止缓存（错误响应不落浏览器/代理缓存） */
    public void write(HttpServletResponse response, int httpStatus, R<?> body, boolean noStore) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        byte[] out = objectMapper.writeValueAsBytes(body);
        response.setStatus(httpStatus);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        if (noStore) {
            response.setHeader("Cache-Control", "no-store");
        }
        response.setContentLength(out.length);
        response.getOutputStream().write(out);
        response.getOutputStream().flush();
    }
}
