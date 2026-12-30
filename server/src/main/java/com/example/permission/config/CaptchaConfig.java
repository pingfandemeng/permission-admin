package com.example.permission.config;

import com.google.code.kaptcha.impl.DefaultKaptcha;
import com.google.code.kaptcha.util.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Properties;

/**
 * 图形验证码配置（kaptcha）
 */
@Configuration
public class CaptchaConfig {

    @Value("${captcha.enabled:true}")
    private boolean enabled;

    @Value("${captcha.expire-seconds:120}")
    private long expireSeconds;

    @Bean
    public DefaultKaptcha defaultKaptcha() {
        DefaultKaptcha kaptcha = new DefaultKaptcha();
        Properties props = new Properties();
        // 不画干扰细线，避免刷子干扰
        props.setProperty("kaptcha.border", "yes");
        props.setProperty("kaptcha.border.color", "105,179,90");
        props.setProperty("kaptcha.textproducer.font.color", "blue");
        props.setProperty("kaptcha.image.width", "120");
        props.setProperty("kaptcha.image.height", "40");
        props.setProperty("kaptcha.textproducer.font.size", "28");
        props.setProperty("kaptcha.session.key", "code");
        // 4 位字符，去掉易混淆字符（0/O/1/l/I）
        props.setProperty("kaptcha.textproducer.char.string", "23456789abcdefghjkmnpqrstuvwxyz");
        props.setProperty("kaptcha.textproducer.char.length", "4");
        props.setProperty("kaptcha.textproducer.font.names", "Arial");
        props.setProperty("kaptcha.noise.impl", "com.google.code.kaptcha.impl.NoNoise");
        kaptcha.setConfig(new Config(props));
        return kaptcha;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public long getExpireSeconds() {
        return expireSeconds > 0 ? expireSeconds : 120;
    }
}
