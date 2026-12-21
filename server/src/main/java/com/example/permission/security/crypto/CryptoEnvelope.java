package com.example.permission.security.crypto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 加密信封：请求体与响应体统一格式 {iv, ciphertext}（均为标准 Base64）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CryptoEnvelope {

    /** 16 字节随机 IV 的 Base64 */
    private String iv;
    /** SM4-CBC 密文的 Base64 */
    private String ciphertext;
}
