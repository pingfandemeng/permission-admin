package com.example.permission.security.crypto;

/**
 * 加密错误码（5001-5009，与业务错误码 401/403/429/1001 等不冲突）。
 */
public enum CryptoErrorCode {

    HANDSHAKE_INVALID(5001, "安全握手无效，请重新握手"),
    SESSION_EXPIRED(5002, "安全会话已失效，请重新握手"),
    TIMESTAMP_INVALID(5003, "请求时间戳超出允许范围，请检查本机时间"),
    REPLAY(5004, "请求已被处理，请勿重复提交"),
    SIGN_INVALID(5005, "请求签名校验失败"),
    DECRYPT_FAILED(5006, "数据解密失败"),
    UNSUPPORTED_ALG(5007, "不支持的加密算法或协议版本，请刷新页面"),
    PAYLOAD_TOO_LARGE(5008, "请求数据过大"),
    TOKEN_REQUIRED(5009, "请通过加密通道访问");

    private final int code;
    private final String message;

    CryptoErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    /** 是否属于加密协议错误码区间 */
    public static boolean isCryptoCode(int code) {
        return code >= 5001 && code <= 5009;
    }
}
