package com.example.permission.security.crypto;

import com.example.permission.common.constant.CacheKeys;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;

/**
 * 国密加密的 Redis 存储：会话、一次性握手 ID、请求防重放 nonce。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CryptoSessionService {

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final CryptoProperties props;

    /** 原子读取并删除握手 ID（兼容 Redis 6.0，不用 GETDEL） */
    private static final DefaultRedisScript<String> GET_AND_DELETE = new DefaultRedisScript<>(
            "local v = redis.call('get', KEYS[1])\n"
                    + "if v then redis.call('del', KEYS[1]) end\n"
                    + "return v", String.class);

    /** 握手 ID 对应的密钥标识 */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HandshakeRecord {
        private String encKeyId;
        private String signKeyId;
    }

    public void saveSession(CryptoSession session) {
        try {
            String json = objectMapper.writeValueAsString(session);
            stringRedisTemplate.opsForValue().set(CacheKeys.CRYPTO_SESSION + session.getSessionId(),
                    json, Duration.ofSeconds(props.getSessionTtlSeconds()));
        } catch (Exception e) {
            throw new IllegalStateException("保存加密会话失败", e);
        }
    }

    /**
     * 读取会话：不存在/超过最长生命周期返回 null；命中后滑动续期。
     */
    public CryptoSession getSession(String sessionId) {
        String json;
        try {
            json = stringRedisTemplate.opsForValue().get(CacheKeys.CRYPTO_SESSION + sessionId);
        } catch (Exception e) {
            log.warn("[crypto] 读取加密会话失败: {}", e.getMessage());
            return null;
        }
        if (json == null) {
            return null;
        }
        CryptoSession session;
        try {
            session = objectMapper.readValue(json, CryptoSession.class);
        } catch (Exception e) {
            log.warn("[crypto] 加密会话反序列化失败，已丢弃");
            stringRedisTemplate.delete(CacheKeys.CRYPTO_SESSION + sessionId);
            return null;
        }
        long now = System.currentTimeMillis();
        if (session.getCreatedAt() + props.getSessionMaxLifetimeSeconds() * 1000L <= now) {
            stringRedisTemplate.delete(CacheKeys.CRYPTO_SESSION + sessionId);
            return null;
        }
        // 滑动续期
        stringRedisTemplate.expire(CacheKeys.CRYPTO_SESSION + sessionId, Duration.ofSeconds(props.getSessionTtlSeconds()));
        return session;
    }

    public void deleteSession(String sessionId) {
        try {
            stringRedisTemplate.delete(CacheKeys.CRYPTO_SESSION + sessionId);
        } catch (Exception e) {
            log.warn("[crypto] 删除加密会话失败: {}", e.getMessage());
        }
    }

    public void createHandshake(String handshakeId, String encKeyId, String signKeyId) {
        try {
            String json = objectMapper.writeValueAsString(new HandshakeRecord(encKeyId, signKeyId));
            stringRedisTemplate.opsForValue().set(CacheKeys.CRYPTO_HANDSHAKE + handshakeId,
                    json, Duration.ofSeconds(props.getHandshakeTtlSeconds()));
        } catch (Exception e) {
            throw new IllegalStateException("保存握手信息失败", e);
        }
    }

    /** 原子读取并删除握手 ID；不存在/过期返回 null */
    public HandshakeRecord consumeHandshake(String handshakeId) {
        String json = stringRedisTemplate.execute(GET_AND_DELETE,
                Collections.singletonList(CacheKeys.CRYPTO_HANDSHAKE + handshakeId));
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, HandshakeRecord.class);
        } catch (Exception e) {
            return null;
        }
    }

    /** 请求 nonce 一次性写入：首次写入返回 true，重复返回 false */
    public boolean markNonce(String sessionId, String nonce) {
        Boolean ok = stringRedisTemplate.opsForValue().setIfAbsent(
                CacheKeys.CRYPTO_NONCE + sessionId + ":" + nonce, "1", Duration.ofSeconds(props.getNonceTtlSeconds()));
        return Boolean.TRUE.equals(ok);
    }
}
