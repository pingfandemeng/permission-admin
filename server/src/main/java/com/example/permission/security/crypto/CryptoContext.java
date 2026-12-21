package com.example.permission.security.crypto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 单次请求的加密上下文（存 request attribute，不使用 ThreadLocal）。
 */
@Getter
@AllArgsConstructor
public class CryptoContext {

    private final String sessionId;
    private final String encKeyHex;
    private final String macKeyHex;
    private final String signKeyId;
    /** 是否处于 Token 加密传输模式 */
    private final boolean encryptToken;

    public byte[] encKey() {
        return CryptoUtils.hexToBytes(encKeyHex);
    }

    public byte[] macKey() {
        return CryptoUtils.hexToBytes(macKeyHex);
    }
}
