package com.example.permission.security.crypto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 握手初始化响应（GET /crypto/handshake）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HandshakeInitVO {

    /** 服务端是否启用加密（off/密钥不可用时为 false，前端走明文兼容） */
    private Boolean enabled;
    /** 当前模式 off | optional | enforce */
    private String mode;
    /** 算法标识 SM4-CBC-HMAC-SM3 */
    private String algorithm;
    /** 一次性握手 ID（32 字节 hex） */
    private String handshakeId;
    /** SM2 加密密钥标识 */
    private String encKeyId;
    /** SM2 加密公钥（130 位 04 开头 hex） */
    private String serverPublicKey;
    /** SM2 签名密钥标识 */
    private String signKeyId;
    /** 服务端时间（毫秒） */
    private Long serverTime;
    /** 握手 ID 有效期（秒） */
    private Long expiresIn;
    /** 是否启用 Token 加密传输 */
    private Boolean encryptToken;
    /** SM2 签名（r||s 128 位 hex） */
    private String signature;
}
