package com.example.permission.security.crypto;

import lombok.Data;

/**
 * 握手提交请求（POST /crypto/handshake，明文传输，此时尚无会话密钥）。
 */
@Data
public class CryptoHandshakeRequest {

    /** GET 握手返回的一次性 ID */
    private String handshakeId;
    /** SM2 加密后的 32 字节 masterKey（C1C3C2 hex，含 04 前缀） */
    private String encryptedMasterKey;
    /** 客户端随机 nonce（32 位 hex） */
    private String clientNonce;
    /** 客户端时间（毫秒时间戳） */
    private Long clientTime;
}
