package com.example.permission.security.crypto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 握手提交响应（POST /crypto/handshake）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HandshakeVO {

    /** 会话 ID（32 字节 hex） */
    private String sessionId;
    /** 服务端时间（毫秒） */
    private Long serverTime;
    /** 会话空闲有效期（秒，滑动续期） */
    private Long expiresIn;
    /** 是否启用 Token 加密传输 */
    private Boolean encryptToken;
    /** SM2 签名（r||s 128 位 hex） */
    private String signature;
}
