package com.example.permission.security;

import com.example.permission.common.constant.CacheKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 会话管理：JWT(jti) 与 Redis 中 LoginUser 一一对应，支持主动失效。
 *
 * <p>Redis 访问约定：
 * <ul>
 *   <li>同一会话的多个键统一走 {@link #deleteSessionKeys}，避免各处重复拼键；</li>
 *   <li>批量操作用 DEL 多键 / SREM 多成员 / pipeline，避免逐键往返；</li>
 *   <li>活跃时间刷新用 Lua 原子节流，消除 GET+SET 竞态。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final JwtTokenProvider jwtTokenProvider;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final long REVOKED_TTL_SECONDS = 24 * 3600;

    /**
     * 活跃时间原子节流：距上次更新不足节流间隔则跳过，否则覆盖写入。
     * 兼容历史遗留的非法值（tonumber 为 nil 时直接覆盖）。
     */
    private static final DefaultRedisScript<Long> TOUCH_ACTIVE = new DefaultRedisScript<>(
            "local v = redis.call('get', KEYS[1])\n"
                    + "local last = tonumber(v)\n"
                    + "if last and (tonumber(ARGV[1]) - last) < tonumber(ARGV[2]) then return 0 end\n"
                    + "redis.call('set', KEYS[1], ARGV[1], 'EX', tonumber(ARGV[3]))\n"
                    + "return 1", Long.class);

    /** 节流间隔：同一会话 60 秒内最多更新一次活跃时间 */
    private static final long ACTIVE_THROTTLE_MS = 60_000L;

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
        redisTemplate.opsForValue().set(CacheKeys.LOGIN_TOKEN + jti, loginUser, expireSeconds, java.util.concurrent.TimeUnit.SECONDS);
        stringRedisTemplate.opsForSet().add(CacheKeys.LOGIN_USER + userId, jti);
        // 索引集合比会话多留 60 秒，避免会话刚创建就过期导致索引残留
        stringRedisTemplate.expire(CacheKeys.LOGIN_USER + userId, expireSeconds + 60, java.util.concurrent.TimeUnit.SECONDS);
        // 在线列表的人性化字段（登录时间），按会话过期自动清理
        stringRedisTemplate.opsForValue().set(CacheKeys.ONLINE_META + jti,
                LocalDateTime.now().format(TIME_FMT), expireSeconds, java.util.concurrent.TimeUnit.SECONDS);
        stringRedisTemplate.opsForValue().set(CacheKeys.ONLINE_ACTIVE + jti,
                String.valueOf(System.currentTimeMillis()), expireSeconds, java.util.concurrent.TimeUnit.SECONDS);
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
            stringRedisTemplate.execute(TOUCH_ACTIVE,
                    Collections.singletonList(CacheKeys.ONLINE_ACTIVE + jti),
                    String.valueOf(System.currentTimeMillis()),
                    String.valueOf(ACTIVE_THROTTLE_MS),
                    String.valueOf(Math.max(expireSeconds, 1)));
        } catch (Exception e) {
            // 活跃时间属于展示信息，写失败不影响请求
            log.debug("刷新会话活跃时间失败: {}", e.getMessage());
        }
    }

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
            deleteSessionKeys(Collections.singletonList(jti), userId);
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
        deleteSessionKeys(Collections.singletonList(jti), null);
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
        if (jtis == null || jtis.isEmpty()) {
            stringRedisTemplate.delete(userKey);
            return;
        }
        deleteSessionKeys(jtis, null);
        // 撤销标记：pipeline 批量写入，一次往返
        stringRedisTemplate.executePipelined((RedisCallback<Object>) conn -> {
            byte[] val = "1".getBytes(StandardCharsets.UTF_8);
            for (String jti : jtis) {
                conn.setEx((CacheKeys.LOGIN_REVOKED + jti).getBytes(StandardCharsets.UTF_8),
                        REVOKED_TTL_SECONDS, val);
            }
            return null;
        });
        stringRedisTemplate.delete(userKey);
    }

    /** 批量删除会话的全部 Redis 键（token/meta/active + 两个集合索引） */
    private void deleteSessionKeys(Collection<String> jtis, Long userId) {
        if (jtis == null || jtis.isEmpty()) {
            return;
        }
        List<String> tokenKeys = new ArrayList<>(jtis.size());
        List<String> stringKeys = new ArrayList<>(jtis.size() * 2);
        for (String jti : jtis) {
            tokenKeys.add(CacheKeys.LOGIN_TOKEN + jti);
            stringKeys.add(CacheKeys.ONLINE_META + jti);
            stringKeys.add(CacheKeys.ONLINE_ACTIVE + jti);
        }
        redisTemplate.delete(tokenKeys);
        stringRedisTemplate.delete(stringKeys);
        stringRedisTemplate.opsForSet().remove(CacheKeys.ONLINE_ALL, jtis.toArray());
        if (userId != null) {
            stringRedisTemplate.opsForSet().remove(CacheKeys.LOGIN_USER + userId, jtis.toArray());
        }
    }

    /** 会话剩余有效期（秒），不存在返回 -1 */
    public long remainSeconds(String jti) {
        Long ttl = redisTemplate.getExpire(CacheKeys.LOGIN_TOKEN + jti, java.util.concurrent.TimeUnit.SECONDS);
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
                return formatEpochMillis(Long.parseLong(v));
            }
        } catch (Exception e) {
            // 时间格式异常或键已过期时回退
        }
        return fallbackLoginTime;
    }

    /**
     * 在线会话列表（管理端）：两条 pipeline 取齐全部数据（会话对象/TTL/撤销标记 + 元数据/活跃时间），
     * 替代逐会话 5+ 次 Redis 往返的 N+1；已过期/已撤销的会话顺带清理出索引。
     */
    public List<OnlineSession> listOnlineSessions(int max) {
        List<OnlineSession> result = new ArrayList<>();
        try {
            Set<String> members = stringRedisTemplate.opsForSet().members(CacheKeys.ONLINE_ALL);
            if (members == null || members.isEmpty()) {
                return result;
            }
            List<String> jtis = new ArrayList<>(members);

            // 管道 A（对象模板）：GET 会话 + TTL + EXISTS 撤销标记，每会话 3 项
            List<Object> sessionPipe = redisTemplate.executePipelined((RedisCallback<Object>) conn -> {
                for (String jti : jtis) {
                    byte[] tokenKey = utf8(CacheKeys.LOGIN_TOKEN + jti);
                    conn.get(tokenKey);
                    conn.ttl(tokenKey);
                    conn.exists(utf8(CacheKeys.LOGIN_REVOKED + jti));
                }
                return null;
            });
            // 管道 B（字符串模板）：登录时间 + 活跃时间，每会话 2 项
            List<Object> metaPipe = stringRedisTemplate.executePipelined((RedisCallback<Object>) conn -> {
                for (String jti : jtis) {
                    conn.get(utf8(CacheKeys.ONLINE_META + jti));
                    conn.get(utf8(CacheKeys.ONLINE_ACTIVE + jti));
                }
                return null;
            });
            if (sessionPipe == null || sessionPipe.size() != jtis.size() * 3
                    || metaPipe == null || metaPipe.size() != jtis.size() * 2) {
                log.warn("读取在线会话 pipeline 结果异常");
                return result;
            }

            List<String> staleJtis = new ArrayList<>();
            for (int i = 0; i < jtis.size(); i++) {
                String jti = jtis.get(i);
                Object userObj = sessionPipe.get(i * 3);
                Object ttlObj = sessionPipe.get(i * 3 + 1);
                Object revokedObj = sessionPipe.get(i * 3 + 2);
                boolean revoked = Boolean.TRUE.equals(revokedObj);
                LoginUser user = userObj instanceof LoginUser ? (LoginUser) userObj : null;
                if (revoked || user == null) {
                    // 会话已过期或被撤销：清理索引，不再展示
                    staleJtis.add(jti);
                    continue;
                }
                if (result.size() >= max) {
                    continue;
                }
                OnlineSession s = new OnlineSession();
                s.setTokenId(jti);
                s.setUserId(user.getUserId());
                s.setUsername(user.getUsername());
                s.setNickname(user.getNickname());
                String loginTime = asString(metaPipe.get(i * 2));
                if (loginTime == null && user.getLoginTime() != null) {
                    loginTime = LocalDateTime.ofInstant(
                            java.time.Instant.ofEpochSecond(user.getLoginTime()),
                            ZoneId.systemDefault()).format(TIME_FMT);
                }
                s.setLoginTime(loginTime == null ? "" : loginTime);
                s.setRemainSeconds(ttlObj instanceof Long ? (Long) ttlObj : -1L);
                s.setLastActiveTime(activeTime(asString(metaPipe.get(i * 2 + 1)), loginTime));
                result.add(s);
            }
            if (!staleJtis.isEmpty()) {
                deleteSessionKeys(staleJtis, null);
            }
        } catch (Exception e) {
            log.warn("读取在线会话失败: {}", e.getMessage());
        }
        return result;
    }

    private String activeTime(String activeMillis, String fallbackLoginTime) {
        if (activeMillis != null && !activeMillis.isEmpty()) {
            try {
                return formatEpochMillis(Long.parseLong(activeMillis));
            } catch (NumberFormatException ignored) {
                // 值异常时回退登录时间
            }
        }
        return fallbackLoginTime;
    }

    private static String formatEpochMillis(long millis) {
        return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), ZoneId.systemDefault())
                .format(TIME_FMT);
    }

    private static String asString(Object obj) {
        return obj instanceof String ? (String) obj : null;
    }

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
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
