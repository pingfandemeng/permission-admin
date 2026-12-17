package com.example.permission.modules.system.log.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.modules.system.config.service.ConfigService;
import com.example.permission.modules.system.log.entity.SysLoginLog;
import com.example.permission.modules.system.log.entity.SysOperLog;
import com.example.permission.modules.system.log.mapper.LoginLogMapper;
import com.example.permission.modules.system.log.mapper.OperLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 日志自动清理：每天凌晨 2 点执行，删除超过保留天数的操作日志与登录日志。
 * 保留天数由系统参数 sys.log.retentionDays 控制（0 表示不清理）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LogCleanTask {

    private final ConfigService configService;
    private final OperLogMapper operLogMapper;
    private final LoginLogMapper loginLogMapper;

    @Scheduled(cron = "0 0 2 * * ?")
    public void cleanExpiredLogs() {
        int days = configService.getLogRetentionDays();
        if (days <= 0) {
            log.info("日志保留天数为 0，跳过自动清理");
            return;
        }
        LocalDateTime threshold = LocalDateTime.now().minusDays(days);
        try {
            int oper = operLogMapper.delete(new LambdaQueryWrapper<SysOperLog>().lt(SysOperLog::getOperTime, threshold));
            int login = loginLogMapper.delete(new LambdaQueryWrapper<SysLoginLog>().lt(SysLoginLog::getLoginTime, threshold));
            log.info("日志自动清理完成：保留 {} 天，删除操作日志 {} 条，登录日志 {} 条", days, oper, login);
        } catch (Exception e) {
            log.warn("日志自动清理失败: {}", e.getMessage());
        }
    }
}
