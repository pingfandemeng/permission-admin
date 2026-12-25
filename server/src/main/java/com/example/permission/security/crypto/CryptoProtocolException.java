package com.example.permission.security.crypto;

/**
 * 加密协议层错误：由 Verifier/Codec 抛出，CryptoFilter 统一捕获后交给 CryptoErrorWriter 写出。
 * httpStatus 默认 400（PAYLOAD_TOO_LARGE 用 413，内部错误用 500）。
 */
public class CryptoProtocolException extends RuntimeException {

    private final CryptoErrorCode code;
    private final int httpStatus;

    public CryptoProtocolException(CryptoErrorCode code, int httpStatus) {
        super(code.name());
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public CryptoErrorCode getCode() {
        return code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
