package com.example.permission.modules.system.config.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.CacheKeys;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.TxAfterCommit;
import com.example.permission.modules.system.config.dto.ConfigDTO;
import com.example.permission.modules.system.config.dto.ConfigQuery;
import com.example.permission.modules.system.config.entity.SysConfig;
import com.example.permission.modules.system.config.mapper.ConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 参数配置业务：CRUD + Redis 缓存读写（缓存不可用时自动回退数据库）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigService {

    private final ConfigMapper configMapper;
    private final StringRedisTemplate stringRedisTemplate;

    /** 兜底默认值：数据库与缓存都读不到时使用，保证业务不因配置丢失而崩溃 */
    private static final String DEFAULT_LOG_RETENTION_DAYS = "90";
    private static final String DEFAULT_LOGIN_MAX_FAIL = "5";
    private static final String DEFAULT_LOGIN_LOCK_MINUTES = "10";
    private static final String DEFAULT_RATE_LIMIT_LOGIN = "20";
    private static final String DEFAULT_RATE_LIMIT_CAPTCHA = "60";
    private static final String DEFAULT_RATE_LIMIT_CRYPTO_HANDSHAKE = "120";
    private static final String DEFAULT_RATE_LIMIT_CRYPTO_INIT = "300";
    private static final String DEFAULT_LOGIN_SINGLE_SESSION = "0";

    /**
     * 读取参数值（先读缓存，缓存未命中再查库并回填）
     */
    public String getValue(String key, String defaultValue) {
        try {
            Object cached = stringRedisTemplate.opsForHash().get(CacheKeys.SYS_CONFIG, key);
            if (cached != null) {
                return cached.toString();
            }
        } catch (Exception e) {
            log.warn("读取参数缓存失败: {}", e.getMessage());
        }
        SysConfig config = configMapper.selectOne(new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, key).last("LIMIT 1"));
        if (config == null || config.getConfigValue() == null) {
            return defaultValue;
        }
        putCache(key, config.getConfigValue());
        return config.getConfigValue();
    }

    public int getInt(String key, int defaultValue) {
        String value = getValue(key, String.valueOf(defaultValue));
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception e) {
            return defaultValue;
        }
    }

    /** 日志保留天数（天，0 表示不自动清理） */
    public int getLogRetentionDays() {
        return getInt(Constants.CFG_LOG_RETENTION_DAYS, Integer.parseInt(DEFAULT_LOG_RETENTION_DAYS));
    }

    public int getLoginMaxFailCount() {
        int value = getInt(Constants.CFG_LOGIN_MAX_FAIL, Integer.parseInt(DEFAULT_LOGIN_MAX_FAIL));
        return value <= 0 ? Integer.parseInt(DEFAULT_LOGIN_MAX_FAIL) : value;
    }

    public int getLoginLockMinutes() {
        int value = getInt(Constants.CFG_LOGIN_LOCK_MINUTES, Integer.parseInt(DEFAULT_LOGIN_LOCK_MINUTES));
        return value <= 0 ? Integer.parseInt(DEFAULT_LOGIN_LOCK_MINUTES) : value;
    }

    public int getRateLimitLogin() {
        return getInt(Constants.CFG_RATE_LIMIT_LOGIN, Integer.parseInt(DEFAULT_RATE_LIMIT_LOGIN));
    }

    public int getRateLimitCaptcha() {
        return getInt(Constants.CFG_RATE_LIMIT_CAPTCHA, Integer.parseInt(DEFAULT_RATE_LIMIT_CAPTCHA));
    }

    /** 国密握手 POST 限流（次/分钟/IP，0 表示不限） */
    public int getRateLimitCryptoHandshake() {
        return getInt(Constants.CFG_RATE_LIMIT_CRYPTO_HANDSHAKE, Integer.parseInt(DEFAULT_RATE_LIMIT_CRYPTO_HANDSHAKE));
    }

    /** 国密握手 GET 宽松防刷（次/分钟/IP，0 表示不限） */
    public int getRateLimitCryptoInit() {
        return getInt(Constants.CFG_RATE_LIMIT_CRYPTO_INIT, Integer.parseInt(DEFAULT_RATE_LIMIT_CRYPTO_INIT));
    }

    /**
     * 是否单端登录：1=只允许一个在线会话（新登录踢掉旧会话），0=允许多端在线
     */
    public boolean isSingleSession() {
        return getInt(Constants.CFG_LOGIN_SINGLE_SESSION, Integer.parseInt(DEFAULT_LOGIN_SINGLE_SESSION)) == 1;
    }

    // ---------------- 管理端 CRUD ----------------

    public PageResult<SysConfig> page(ConfigQuery query) {
        LambdaQueryWrapper<SysConfig> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getConfigName())) {
            wrapper.like(SysConfig::getConfigName, query.getConfigName().trim());
        }
        if (StringUtils.hasText(query.getConfigKey())) {
            wrapper.like(SysConfig::getConfigKey, query.getConfigKey().trim());
        }
        wrapper.orderByAsc(SysConfig::getId);
        Page<SysConfig> page = configMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return PageResult.of(page);
    }

    public SysConfig detail(Long id) {
        SysConfig config = configMapper.selectById(id);
        if (config == null) {
            throw new ServiceException("参数不存在或已删除");
        }
        return config;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long add(ConfigDTO dto) {
        String key = dto.getConfigKey().trim();
        Long count = configMapper.selectCount(new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, key));
        if (count != null && count > 0) {
            throw new ServiceException("参数键名已存在: " + key);
        }
        SysConfig config = new SysConfig();
        config.setConfigName(dto.getConfigName().trim());
        config.setConfigKey(key);
        config.setConfigValue(dto.getConfigValue().trim());
        config.setConfigType(0);
        config.setRemark(dto.getRemark() == null ? "" : dto.getRemark().trim());
        try {
            configMapper.insert(config);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一索引 uk_config_key 冲突
            throw new ServiceException("参数键名已存在: " + key);
        }
        // 缓存回填放到事务提交后：回滚时不应把未生效的值写进缓存
        TxAfterCommit.run(() -> putCache(key, config.getConfigValue()));
        return config.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, ConfigDTO dto) {
        SysConfig config = detail(id);
        String oldKey = config.getConfigKey();
        String key = dto.getConfigKey().trim();
        if (!key.equals(oldKey)) {
            Long count = configMapper.selectCount(new LambdaQueryWrapper<SysConfig>()
                    .eq(SysConfig::getConfigKey, key).ne(SysConfig::getId, id));
            if (count != null && count > 0) {
                throw new ServiceException("参数键名已存在: " + key);
            }
        }
        config.setConfigName(dto.getConfigName().trim());
        config.setConfigKey(key);
        config.setConfigValue(dto.getConfigValue().trim());
        if (dto.getRemark() != null) {
            config.setRemark(dto.getRemark().trim());
        }
        try {
            configMapper.updateById(config);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一索引 uk_config_key 冲突
            throw new ServiceException("参数键名已存在: " + key);
        }
        // 缓存操作放到事务提交后：回滚时不应误清/误写缓存
        TxAfterCommit.run(() -> {
            if (!key.equals(oldKey)) {
                evictCache(oldKey);
            }
            putCache(key, config.getConfigValue());
        });
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteByIds(List<Long> ids) {
        List<String> deletedKeys = new ArrayList<>();
        for (Long id : ids) {
            if (id == null) {
                continue;
            }
            SysConfig config = detail(id);
            if (Integer.valueOf(1).equals(config.getConfigType())) {
                throw new ServiceException("内置参数「" + config.getConfigName() + "」不允许删除");
            }
            configMapper.deleteById(id);
            deletedKeys.add(config.getConfigKey());
        }
        // 缓存清理放到事务提交后：回滚时不应误删缓存
        if (!deletedKeys.isEmpty()) {
            TxAfterCommit.run(() -> deletedKeys.forEach(this::evictCache));
        }
    }

    // ---------------- 缓存 ----------------

    private void putCache(String key, String value) {
        try {
            stringRedisTemplate.opsForHash().put(CacheKeys.SYS_CONFIG, key, value);
        } catch (Exception e) {
            log.warn("写入参数缓存失败: {}", e.getMessage());
        }
    }

    private void evictCache(String key) {
        try {
            stringRedisTemplate.opsForHash().delete(CacheKeys.SYS_CONFIG, key);
        } catch (Exception e) {
            log.warn("删除参数缓存失败: {}", e.getMessage());
        }
    }
}
