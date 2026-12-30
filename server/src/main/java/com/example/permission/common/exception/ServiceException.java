package com.example.permission.common.exception;

/**
 * 业务异常：由全局异常处理器捕获后返回统一 JSON
 */
public class ServiceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int code;

    public ServiceException(String message) {
        super(message);
        // 业务校验失败统一按 400 返回（前端只特判 401/403/429，不依赖 500）
        this.code = 400;
    }

    public ServiceException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
