package com.example.permission.security.crypto;

/**
 * 加密协议 canonical string 构建（请求/响应签名的原文）。
 * 字节定义与固定向量见方案 4.1.2 / 4.1.3，任何改动都会被 CryptoVectorTest 锁死。
 */
public final class CryptoCanonical {

    private CryptoCanonical() {
    }

    public static String request(String method, String requestUri, String rawQuery, String sessionId,
                                 String timestamp, String nonce, String ivBase64,
                                 String ciphertextDigest, String authDigest) {
        return CryptoConstants.CANON_REQUEST + "\n"
                + method.toUpperCase() + "\n"
                + requestUri + "\n"
                + rawQuery + "\n"
                + sessionId + "\n"
                + timestamp + "\n"
                + nonce + "\n"
                + ivBase64 + "\n"
                + ciphertextDigest + "\n"
                + authDigest;
    }

    public static String response(int status, String sessionId, String timestamp, String nonce,
                                  String ivBase64, String ciphertextDigest) {
        return CryptoConstants.CANON_RESPONSE + "\n"
                + status + "\n"
                + sessionId + "\n"
                + timestamp + "\n"
                + nonce + "\n"
                + ivBase64 + "\n"
                + ciphertextDigest;
    }
}
