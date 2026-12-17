package com.example.permission.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 签发与解析（无状态部分）
 */
@Slf4j
@Component
public class JwtTokenProvider {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.expire-seconds}")
    private long expireSeconds;

    private SecretKey getKey() {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        // HS256 要求密钥至少 256 bit（32 字节），不足时做一次 SHA-256 派生
        if (bytes.length < 32) {
            try {
                bytes = java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
            } catch (Exception e) {
                throw new IllegalStateException("JWT 密钥派生失败", e);
            }
        }
        return Keys.hmacShaKeyFor(bytes);
    }

    /**
     * 签发 token
     *
     * @param userId 用户ID
     * @return 令牌对象
     */
    public TokenInfo createToken(Long userId) {
        String jti = UUID.randomUUID().toString().replace("-", "");
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expireSeconds * 1000L);
        String token = Jwts.builder()
                .setSubject(String.valueOf(userId))
                .setId(jti)
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(getKey(), SignatureAlgorithm.HS256)
                .compact();
        return new TokenInfo(token, jti, expireSeconds, expiry.getTime());
    }

    /**
     * 解析 token，失败返回 null（过期、签名错误、格式错误）
     */
    public Claims parse(String token) {
        try {
            return Jwts.parserBuilder().setSigningKey(getKey()).build().parseClaimsJws(token).getBody();
        } catch (Exception e) {
            log.debug("JWT 解析失败: {}", e.getMessage());
            return null;
        }
    }

    public long getExpireSeconds() {
        return expireSeconds;
    }

    public static class TokenInfo {
        private final String token;
        private final String jti;
        private final long expiresIn;
        private final long expireAt;

        public TokenInfo(String token, String jti, long expiresIn, long expireAt) {
            this.token = token;
            this.jti = jti;
            this.expiresIn = expiresIn;
            this.expireAt = expireAt;
        }

        public String getToken() {
            return token;
        }

        public String getJti() {
            return jti;
        }

        public long getExpiresIn() {
            return expiresIn;
        }

        public long getExpireAt() {
            return expireAt;
        }
    }
}
