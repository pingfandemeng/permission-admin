package com.example.permission.security.crypto;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

import java.util.ArrayList;
import java.util.List;

/**
 * 国密接口加密配置（crypto.*）。
 * 密钥只允许通过环境变量/外部配置文件注入，仓库内不写任何真实私钥。
 */
@Data
@Component
@ConfigurationProperties(prefix = "crypto")
public class CryptoProperties {

    /** 总开关；false 等价 mode=off */
    private boolean enabled = true;

    /** off | optional | enforce */
    private String mode = "optional";

    /** 固定算法标识 */
    private String algorithm = "SM4-CBC-HMAC-SM3";

    /** 是否把 JWT 也放入 X-Crypto-Auth 加密传输（enforce 模式下生产应开启） */
    private boolean encryptToken = false;

    /** enforce+encrypt-token 时是否仍允许明文 Token 头（false=拒绝明文 Token，防旧客户端降级） */
    private boolean allowPlaintextToken = true;

    /** 会话空闲超时（秒），每次成功请求滑动续期 */
    private long sessionTtlSeconds = 1800;

    /** 会话最长存活时间（秒），超过必须重新握手 */
    private long sessionMaxLifetimeSeconds = 28800;

    /** 请求/响应时间戳允许偏差（秒） */
    private long timestampSkewSeconds = 300;

    /** 请求 nonce 保留时长（秒），应大于 2 倍时间戳窗口 */
    private long nonceTtlSeconds = 600;

    /** 握手一次性 ID 有效期（秒） */
    private long handshakeTtlSeconds = 60;

    /** 加密信封最大体积 */
    private DataSize maxBodySize = DataSize.ofMegabytes(2);

    /** 不参与加密的路径（去掉 context-path 后匹配） */
    private List<String> excludePaths = new ArrayList<>();

    private Sm2 sm2 = new Sm2();

    @Data
    public static class Sm2 {
        /** SM2 加密密钥对（客户端用它加密 masterKey） */
        private String encKeyId = "sm2-enc-v1";
        private String encPublicKey = "";
        private String encPrivateKey = "";
        /** SM2 签名密钥对（前端用构建期固定的公钥验签握手响应） */
        private String signKeyId = "sm2-sign-v1";
        private String signPublicKey = "";
        private String signPrivateKey = "";
    }

    public boolean isOff() {
        return !enabled || "off".equalsIgnoreCase(mode);
    }

    public boolean isEnforce() {
        return enabled && "enforce".equalsIgnoreCase(mode);
    }

    public boolean isOptional() {
        return enabled && "optional".equalsIgnoreCase(mode);
    }
}
