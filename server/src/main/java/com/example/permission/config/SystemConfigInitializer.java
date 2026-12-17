package com.example.permission.config;

import com.example.permission.common.constant.CacheKeys;
import com.example.permission.common.constant.Constants;
import com.example.permission.modules.system.config.entity.SysConfig;
import com.example.permission.modules.system.config.mapper.ConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 启动时预热系统参数到 Redis（sys:config Hash），
 * 避免每次读取参数都打数据库；参数修改后由 ConfigService 刷新缓存。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SystemConfigInitializer implements ApplicationRunner {

    private final ConfigMapper configMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void run(ApplicationArguments args) {
        try {
            List<SysConfig> list = configMapper.selectList(null);
            Map<String, String> map = new HashMap<>();
            for (SysConfig c : list) {
                map.put(c.getConfigKey(), c.getConfigValue() == null ? "" : c.getConfigValue());
            }
            if (!map.isEmpty()) {
                stringRedisTemplate.delete(CacheKeys.SYS_CONFIG);
                stringRedisTemplate.opsForHash().putAll(CacheKeys.SYS_CONFIG, map);
            }
            log.info("系统参数缓存预热完成，共 {} 项", map.size());
        } catch (Exception e) {
            log.warn("系统参数缓存预热失败（将回退读库）: {}", e.getMessage());
        }
    }
}
