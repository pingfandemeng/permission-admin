package com.example.permission.security.crypto;

import com.example.permission.common.core.R;
import com.example.permission.common.util.JsonResponseWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 加密协议错误统一写出：明文 R JSON（HTTP 400，5008 用 413）+ no-store + 告警日志。
 * 会话尚未建立（或验签失败）时无法加密错误响应，因此按约定返回明文。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CryptoErrorWriter {

    private final JsonResponseWriter jsonWriter;

    /**
     * @param sessionId 命中会话时用于日志定位（可为 null / 未通过校验的原始值）
     */
    public void write(HttpServletRequest request, HttpServletResponse response,
                      CryptoErrorCode code, int httpStatus, String sessionId) throws IOException {
        // 用应用内路径（去掉 context-path 前缀 /api），日志与前端实际请求路径保持一致
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        log.warn("[crypto] {} {} -> {} ({}){}", request.getMethod(), path,
                code.getCode(), code.name(), sessionId == null ? "" : " sid=" + shortId(sessionId));
        jsonWriter.write(response, httpStatus, R.fail(code.getCode(), code.getMessage()), true);
    }

    private static String shortId(String sessionId) {
        return sessionId.length() > 8 ? sessionId.substring(0, 8) : sessionId;
    }
}
