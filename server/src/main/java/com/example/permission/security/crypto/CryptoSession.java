package com.example.permission.security.crypto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 国密接口加密会话（存 Redis crypto:session:{sessionId}，JSON 序列化）。
 * encKey/macKey 以 hex 存储；不存明文 JWT。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CryptoSession {

    private String sessionId;
    /** SM4 密钥，16 字节 hex（32 字符） */
    private String encKeyHex;
    /** HMAC-SM3 密钥，32 字节 hex（64 字符） */
    private String macKeyHex;
    /** 创建时间（毫秒时间戳），用于判断最长生命周期 */
    private long createdAt;
    /** 握手时使用的签名密钥 ID */
    private String signKeyId;
}
