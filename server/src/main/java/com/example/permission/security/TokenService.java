package com.example.permission.security;

import com.example.permission.common.constant.CacheKeys;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 会话管理：JWT(jti) 与 Redis 中 LoginUser 一一对应，支持主动失效
 */
@Component
@RequiredArgsConstructor
public class TokenService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final JwtTokenProvider jwtTokenProvider;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 判断 token 是否为本系统签发且仍在有效期内的 JWT（验签 + 未过期）
     */
    public boolean isValidToken(String token) {
        return token != null && !token.isEmpty() && jwtTokenProvider.parse(token) != null;
    }

    /**
     * 登录成功后写入会话
     *
     * @param jti        JWT 唯一ID
     * @param userId     用户ID
     * @param loginUser  登录用户（含权限集合）
     * @param expireSeconds 有效期（秒）
     */
    public void saveSession(String jti, Long userId, LoginUser loginUser, long expireSeconds) {
        redisTemplate.opsForValue().set(CacheKeys.LOGIN_TOKEN + jti, loginUser, expireSeconds, TimeUnit.SECONDS);
        stringRedisTemplate.opsForSet().add(CacheKeys.LOGIN_USER + userId, jti);
        // 索引集合比会话多留 60 秒，避免会话刚创建就过期导致索引残留
        stringRedisTemplate.expire(CacheKeys.LOGIN_USER + userId, expireSeconds + 60, TimeUnit.SECONDS);
        // 在线列表的人性化字段（登录时间），按会话过期自动清理
        stringRedisTemplate.opsForValue().set(CacheKeys.ONLINE_META + jti,
                LocalDateTime.now().format(TIME_FMT), expireSeconds, TimeUnit.SECONDS);
        stringRedisTemplate.opsForValue().set(CacheKeys.ONLINE_ACTIVE + jti,
                String.valueOf(System.currentTimeMillis()), expireSeconds, TimeUnit.SECONDS);
        stringRedisTemplate.opsForSet().add(CacheKeys.ONLINE_ALL, jti);
    }

    /**
     * 刷新会话活跃时间（每个请求调用，按 jti 节流：同一会话 60 秒内只写一次 Redis）
     */
    public void touchActive(String jti, long expireSeconds) {
        if (jti == null || jti.isEmpty()) {
            return;
        }
        try {
            String key = CacheKeys.ONLINE_ACTIVE + jti;
            String last = stringRedisTemplate.opsForValue().get(key);
            long now = System.currentTimeMillis();
            if (last != null) {
                try {
                    if (now - Long.parseLong(last) < ACTIVE_THROTTLE_MS) {
                        return;
                    }
                } catch (NumberFormatException ignored) {
                    // 值异常时直接覆盖
                }
            }
            stringRedisTemplate.opsForValue().set(key, String.valueOf(now),
                    Math.max(expireSeconds, 1), TimeUnit.SECONDS);
        } catch (Exception e) {
            // 活跃时间属于展示信息，写失败不影响请求
            org.slf4j.LoggerFactory.getLogger(TokenService.class).debug("刷新会话活跃时间失败: {}", e.getMessage());
        }
    }

    /** 节流间隔：同一会话 60 秒内最多更新一次活跃时间 */
    private static final long ACTIVE_THROTTLE_MS = 60_000L;

    /**
     * 按 jti 取会话：不存在或被撤销返回 null
     */
    public LoginUser getSession(String jti) {
        if (jti == null || jti.isEmpty()) {
            return null;
        }
        if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(CacheKeys.LOGIN_REVOKED + jti))) {
            return null;
        }
        Object obj = redisTemplate.opsForValue().get(CacheKeys.LOGIN_TOKEN + jti);
        return obj instanceof LoginUser ? (LoginUser) obj : null;
    }

    /**
     * 登出：删除单个会话
     */
    public void removeSession(String jti, Long userId) {
        if (jti != null) {
            redisTemplate.delete(CacheKeys.LOGIN_TOKEN + jti);
            stringRedisTemplate.delete(CacheKeys.ONLINE_META + jti);
            stringRedisTemplate.delete(CacheKeys.ONLINE_ACTIVE + jti);
            stringRedisTemplate.opsForSet().remove(CacheKeys.ONLINE_ALL, jti);
            if (userId != null) {
                stringRedisTemplate.opsForSet().remove(CacheKeys.LOGIN_USER + userId, jti);
            }
        }
    }

    /**
     * 强制单个会话下线（按 jti），返回该会话对应的用户ID（不存在返回 null）
     */
    public Long removeSessionByJti(String jti) {
        if (jti == null || jti.isEmpty()) {
            return null;
        }
        Object obj = redisTemplate.opsForValue().get(CacheKeys.LOGIN_TOKEN + jti);
        redisTemplate.delete(CacheKeys.LOGIN_TOKEN + jti);
        stringRedisTemplate.delete(CacheKeys.ONLINE_META + jti);
        stringRedisTemplate.delete(CacheKeys.ONLINE_ACTIVE + jti);
        stringRedisTemplate.opsForSet().remove(CacheKeys.ONLINE_ALL, jti);
        if (obj instanceof LoginUser) {
            Long userId = ((LoginUser) obj).getUserId();
            stringRedisTemplate.opsForSet().remove(CacheKeys.LOGIN_USER + userId, jti);
            return userId;
        }
        return null;
    }

    /**
     * 踢下线：清除某用户全部会话，并登记撤销标记防止并发请求把会话写回
     */
    public void kickOutUser(Long userId) {
        if (userId == null) {
            return;
        }
        String userKey = CacheKeys.LOGIN_USER + userId;
        Set<String> jtis = stringRedisTemplate.opsForSet().members(userKey);
        List<String> list = jtis == null ? new ArrayList<>() : new ArrayList<>(jtis);
        for (String jti : list) {
            redisTemplate.delete(CacheKeys.LOGIN_TOKEN + jti);
            stringRedisTemplate.delete(CacheKeys.ONLINE_META + jti);
            stringRedisTemplate.delete(CacheKeys.ONLINE_ACTIVE + jti);
            stringRedisTemplate.opsForSet().remove(CacheKeys.ONLINE_ALL, jti);
            stringRedisTemplate.opsForValue().set(CacheKeys.LOGIN_REVOKED + jti, "1", 24, TimeUnit.HOURS);
        }
        stringRedisTemplate.delete(userKey);
    }

    /** 会话剩余有效期（秒），不存在返回 -1 */
    public long remainSeconds(String jti) {
        Long ttl = redisTemplate.getExpire(CacheKeys.LOGIN_TOKEN + jti, TimeUnit.SECONDS);
        return ttl == null ? -1 : ttl;
    }

    /** 会话登录时间（命中元数据才返回） */
    public String onlineLoginTime(String jti) {
        return stringRedisTemplate.opsForValue().get(CacheKeys.ONLINE_META + jti);
    }

    /**
     * 会话最近活跃时间：优先取 online:active；旧会话没有该键时回退为登录时间
     */
    public String onlineActiveTime(String jti, String fallbackLoginTime) {
        try {
            String v = stringRedisTemplate.opsForValue().get(CacheKeys.ONLINE_ACTIVE + jti);
            if (v != null && !v.isEmpty()) {
                return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(Long.parseLong(v)),
                        java.time.ZoneId.systemDefault()).format(TIME_FMT);
            }
        } catch (Exception e) {
            // 时间格式异常或键已过期时回退
        }
        return fallbackLoginTime;
    }

    /**
     * 在线会话列表（管理端）：读取 online:all 索引，逐个校验会话仍有效（已过期/已撤销的清理掉）
     */
    public List<OnlineSession> listOnlineSessions(int max) {
        List<OnlineSession> result = new ArrayList<>();
        try {
            Set<String> members = stringRedisTemplate.opsForSet().members(CacheKeys.ONLINE_ALL);
            if (members == null) {
                return result;
            }
            for (String jti : members) {
                if (result.size() >= max) {
                    break;
                }
                LoginUser user = getSession(jti);
                if (user == null) {
                    stringRedisTemplate.opsForSet().remove(CacheKeys.ONLINE_ALL, jti);
                    stringRedisTemplate.delete(CacheKeys.ONLINE_META + jti);
                    continue;
                }
                OnlineSession s = new OnlineSession();
                s.setTokenId(jti);
                s.setUserId(user.getUserId());
                s.setUsername(user.getUsername());
                s.setNickname(user.getNickname());
                String loginTime = onlineLoginTime(jti);
                if (loginTime == null && user.getLoginTime() != null) {
                    loginTime = java.time.LocalDateTime.ofInstant(
                            java.time.Instant.ofEpochSecond(user.getLoginTime()),
                            java.time.ZoneId.systemDefault()).format(TIME_FMT);
                }
                s.setLoginTime(loginTime == null ? "" : loginTime);
                s.setRemainSeconds(remainSeconds(jti));
                s.setLastActiveTime(onlineActiveTime(jti, loginTime));
                result.add(s);
            }
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(TokenService.class).warn("读取在线会话失败: {}", e.getMessage());
        }
        return result;
    }

    /**
     * 在线会话只读快照（避免直接暴露 Redis 结构给上层）
     */
    public static class OnlineSession {
        private String tokenId;
        private Long userId;
        private String username;
        private String nickname;
        private String loginTime;
        private String lastActiveTime;
        private Long remainSeconds;

        public String getTokenId() { return tokenId; }
        public void setTokenId(String tokenId) { this.tokenId = tokenId; }
        public Long getUserId() { return userId; }
        public void setUserId(Long userId) { this.userId = userId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getNickname() { return nickname; }
        public void setNickname(String nickname) { this.nickname = nickname; }
        public String getLoginTime() { return loginTime; }
        public void setLoginTime(String loginTime) { this.loginTime = loginTime; }
        public String getLastActiveTime() { return lastActiveTime; }
        public void setLastActiveTime(String lastActiveTime) { this.lastActiveTime = lastActiveTime; }
        public Long getRemainSeconds() { return remainSeconds; }
        public void setRemainSeconds(Long remainSeconds) { this.remainSeconds = remainSeconds; }
    }
}
