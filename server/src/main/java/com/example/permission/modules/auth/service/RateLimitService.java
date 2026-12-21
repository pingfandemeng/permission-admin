package com.example.permission.modules.auth.service;

import com.example.permission.common.constant.CacheKeys;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.config.service.ConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;

/**
 * 简易接口限流：按「场景 + IP」在 Redis 做 1 分钟固定窗口计数。
 * 阈值来自系统参数（可在「参数配置」中调整，0 表示不限流）。
 * 说明：固定窗口在边界处最多放大一倍流量，对登录/验证码防刷已足够；如需更精确可改滑动窗口。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitService {

    private final StringRedisTemplate stringRedisTemplate;
    private final ConfigService configService;

    /**
     * 原子自增并保证有 TTL：
     *  - 第一次 INCR（结果为 1）时设置过期；
     *  - 兼容历史遗留的「没有 TTL 的键」（ttl < 0 时补设），避免永久限流。
     */
    private static final DefaultRedisScript<Long> INCR_WITH_TTL = new DefaultRedisScript<>(
            "local c = redis.call('incr', KEYS[1])\n"
                    + "local t = redis.call('ttl', KEYS[1])\n"
                    + "if c == 1 or t < 0 then redis.call('expire', KEYS[1], tonumber(ARGV[1])) end\n"
                    + "return c", Long.class);

    public static final String SCENE_LOGIN = "login";
    public static final String SCENE_CAPTCHA = "captcha";
    public static final String SCENE_CRYPTO_HANDSHAKE = "crypto:handshake";
    public static final String SCENE_CRYPTO_INIT = "crypto:init";

    /**
     * 校验是否超出限流，超出由调用方或本方法抛出 429 业务码
     *
     * @param scene  场景（login / captcha）
     * @param ip     客户端 IP
     * @param limit  每分钟上限，<=0 表示不限流
     */
    public void check(String scene, String ip, int limit) {
        if (limit <= 0 || ip == null || ip.isEmpty()) {
            return;
        }
        String key = CacheKeys.RATE_LIMIT + scene + ":" + ip;
        Long count;
        try {
            // INCR 与 EXPIRE 必须原子完成：先 INCR 再 EXPIRE 若中途失败会留下永不过期的计数键，导致该 IP 被永久限流
            count = stringRedisTemplate.execute(INCR_WITH_TTL, Collections.singletonList(key), "60");
        } catch (Exception e) {
            // Redis 异常不影响可用性（可用性优先）
            log.warn("限流计数失败，跳过本次限流: {}", e.getMessage());
            return;
        }
        if (count != null && count > limit) {
            throw new ServiceException(429, "操作过于频繁，请稍后再试");
        }
    }

    /** 登录接口限流 */
    public void checkLogin(String ip) {
        check(SCENE_LOGIN, ip, configService.getRateLimitLogin());
    }

    /** 验证码接口限流 */
    public void checkCaptcha(String ip) {
        check(SCENE_CAPTCHA, ip, configService.getRateLimitCaptcha());
    }

    /** 国密握手 POST（SM2 解密开销大，主要限流靠这里） */
    public void checkCryptoHandshake(String ip) {
        check(SCENE_CRYPTO_HANDSHAKE, ip, configService.getRateLimitCryptoHandshake());
    }

    /** 国密握手 GET（宽松防刷，避免 NAT 出口下误伤） */
    public void checkCryptoInit(String ip) {
        check(SCENE_CRYPTO_INIT, ip, configService.getRateLimitCryptoInit());
    }
}
