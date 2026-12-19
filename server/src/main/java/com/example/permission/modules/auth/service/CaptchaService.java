package com.example.permission.modules.auth.service;

import com.example.permission.config.CaptchaConfig;
import com.example.permission.common.constant.CacheKeys;
import com.example.permission.modules.auth.vo.CaptchaVO;
import com.google.code.kaptcha.impl.DefaultKaptcha;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 图形验证码业务：生成 + 校验（一次性使用，校验后立即删除）
 */
@Service
@RequiredArgsConstructor
public class CaptchaService {

    private final DefaultKaptcha defaultKaptcha;
    private final StringRedisTemplate stringRedisTemplate;
    private final CaptchaConfig captchaConfig;

    /** 原子读取并删除验证码，避免并发请求重复使用同一个验证码 */
    private static final DefaultRedisScript<String> GET_AND_DELETE = new DefaultRedisScript<>(
            "local v = redis.call('get', KEYS[1])\n"
                    + "if v then redis.call('del', KEYS[1]) end\n"
                    + "return v", String.class);

    public CaptchaVO generate() {
        CaptchaVO vo = new CaptchaVO();
        vo.setEnabled(captchaConfig.isEnabled());
        if (!captchaConfig.isEnabled()) {
            return vo;
        }
        String uuid = UUID.randomUUID().toString().replace("-", "");
        String text = defaultKaptcha.createText();
        BufferedImage image = defaultKaptcha.createImage(text);
        long expireSeconds = captchaConfig.getExpireSeconds() > 0 ? captchaConfig.getExpireSeconds() : 120L;
        stringRedisTemplate.opsForValue().set(CacheKeys.CAPTCHA + uuid, text, expireSeconds, TimeUnit.SECONDS);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "jpg", out);
            vo.setUuid(uuid);
            vo.setImg("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(out.toByteArray()));
            return vo;
        } catch (IOException e) {
            throw new IllegalStateException("验证码生成失败", e);
        }
    }

    /**
     * 校验验证码：不区分大小写；无论对错都删除，防止重放
     */
    public void validate(String uuid, String code) {
        if (!captchaConfig.isEnabled()) {
            return;
        }
        if (uuid == null || uuid.isEmpty() || code == null || code.trim().isEmpty()) {
            throw new com.example.permission.common.exception.ServiceException(1003, "请输入验证码");
        }
        String key = CacheKeys.CAPTCHA + uuid;
        String expected = stringRedisTemplate.execute(GET_AND_DELETE, Collections.singletonList(key));
        if (expected == null) {
            throw new com.example.permission.common.exception.ServiceException(1003, "验证码已过期，请刷新重试");
        }
        if (!expected.equalsIgnoreCase(code.trim())) {
            throw new com.example.permission.common.exception.ServiceException(1003, "验证码错误");
        }
    }
}
