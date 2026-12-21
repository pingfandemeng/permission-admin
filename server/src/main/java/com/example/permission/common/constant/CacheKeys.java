package com.example.permission.common.constant;

/**
 * Redis Key 统一收口，避免散落硬编码导致 key 冲突
 */
public interface CacheKeys {

    /** 登录会话：login:token:{jti} -> LoginUser（TTL = JWT 过期时间） */
    String LOGIN_TOKEN = "login:token:";

    /** 用户会话索引：login:user:{userId} -> Set&lt;jti&gt;（用于踢下线） */
    String LOGIN_USER = "login:user:";

    /** 用户已撤销的 jti：login:revoked:{jti} -> "1"，TTL 至 JWT 过期 */
    String LOGIN_REVOKED = "login:revoked:";

    /** 图形验证码：captcha:{uuid} -> code */
    String CAPTCHA = "captcha:";

    /** 登录失败计数：login:fail:{username} -> count */
    String LOGIN_FAIL = "login:fail:";

    /** 接口限流计数：rate:limit:{scene}:{ip} -> count */
    String RATE_LIMIT = "rate:limit:";

    /** 系统参数缓存：sys:config -> Hash{key,value} */
    String SYS_CONFIG = "sys:config";

    /** 在线会话元数据：online:meta:{jti} -> {"username":..,"loginTime":".."} */
    String ONLINE_META = "online:meta:";

    /** 在线会话总索引：online:all -> Set<jti>（用于强制下线指定会话） */
    String ONLINE_ALL = "online:all";

    /** 会话最近活跃时间：online:active:{jti} -> 毫秒时间戳（请求节流更新） */
    String ONLINE_ACTIVE = "online:active:";

    /** 国密接口加密会话：crypto:session:{sessionId} -> CryptoSession JSON（TTL 滑动） */
    String CRYPTO_SESSION = "crypto:session:";

    /** 国密握手一次性 ID：crypto:handshake:{handshakeId} -> JSON（TTL 60s，消费即删） */
    String CRYPTO_HANDSHAKE = "crypto:handshake:";

    /** 国密请求防重放：crypto:nonce:{sessionId}:{nonce} -> "1"（TTL 600s） */
    String CRYPTO_NONCE = "crypto:nonce:";
}
