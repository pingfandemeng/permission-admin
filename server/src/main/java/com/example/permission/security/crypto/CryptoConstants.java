package com.example.permission.security.crypto;

/**
 * 国密接口加密协议常量（v1）。
 * 所有头名、canonical 标签、请求属性名统一收口，避免前后端/过滤器散落硬编码。
 */
public final class CryptoConstants {

    private CryptoConstants() {
    }

    /** 固定算法标识 */
    public static final String ALGORITHM = "SM4-CBC-HMAC-SM3";
    /** 协议版本 */
    public static final String PROTOCOL_VERSION = "1";

    public static final String HDR_VERSION = "X-Crypto-Version";
    public static final String HDR_SESSION = "X-Crypto-Session";
    public static final String HDR_TIMESTAMP = "X-Crypto-Timestamp";
    public static final String HDR_NONCE = "X-Crypto-Nonce";
    public static final String HDR_SIGN = "X-Crypto-Sign";
    public static final String HDR_ALG = "X-Crypto-Alg";
    public static final String HDR_AUTH = "X-Crypto-Auth";

    /** request attribute：CryptoContext */
    public static final String ATTR_CONTEXT = "crypto.context";
    /** request attribute：解密后的 JWT（供 JwtAuthenticationFilter 优先读取） */
    public static final String ATTR_AUTH_TOKEN = "crypto.authToken";

    /** canonical string 前缀（第一行） */
    public static final String CANON_HANDSHAKE = "pm-handshake-v1";
    public static final String CANON_SESSION = "pm-session-v1";
    public static final String CANON_REQUEST = "pm-request-v1";
    public static final String CANON_RESPONSE = "pm-response-v1";

    /** HMAC-SM3 KDF 用途标签 */
    public static final String KDF_ENC_LABEL = "pm:enc:v1";
    public static final String KDF_MAC_LABEL = "pm:mac:v1";

    /** SM3(空字节) 的小写 hex：无 body 请求的 ciphertextDigest */
    public static final String SM3_EMPTY_HEX =
            "1ab21d8355cfa17f8e61194831e81a8f22bec8c728fefb747ed035eb5082aa2b";

    /** 无 X-Crypto-Auth 时 authDigest 的固定占位（避免空行歧义） */
    public static final String AUTH_DIGEST_ABSENT = "-";

    /** SM2 曲线名 */
    public static final String SM2_CURVE = "sm2p256v1";
}
