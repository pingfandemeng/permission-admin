package com.example.permission.modules.system.log.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.core.PageResult;
import com.example.permission.modules.system.log.dto.LoginLogQuery;
import com.example.permission.modules.system.log.entity.SysLoginLog;
import com.example.permission.modules.system.log.mapper.LoginLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 登录日志业务
 */
@Service
@RequiredArgsConstructor
public class LoginLogService {

    private final LoginLogMapper loginLogMapper;

    public PageResult<SysLoginLog> page(LoginLogQuery query) {
        LambdaQueryWrapper<SysLoginLog> wrapper = new LambdaQueryWrapper<>();
        if (query.getUsername() != null && !query.getUsername().trim().isEmpty()) {
            wrapper.like(SysLoginLog::getUsername, query.getUsername().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysLoginLog::getStatus, query.getStatus());
        }
        if (query.getIpaddr() != null && !query.getIpaddr().trim().isEmpty()) {
            wrapper.like(SysLoginLog::getIpaddr, query.getIpaddr().trim());
        }
        try {
            if (query.getBeginTime() != null && !query.getBeginTime().isEmpty()) {
                wrapper.ge(SysLoginLog::getLoginTime, LocalDate.parse(query.getBeginTime(), DateTimeFormatter.ISO_DATE).atStartOfDay());
            }
            if (query.getEndTime() != null && !query.getEndTime().isEmpty()) {
                wrapper.lt(SysLoginLog::getLoginTime, LocalDate.parse(query.getEndTime(), DateTimeFormatter.ISO_DATE).plusDays(1).atStartOfDay());
            }
        } catch (Exception ignored) {
        }
        wrapper.orderByDesc(SysLoginLog::getId);
        Page<SysLoginLog> page = loginLogMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return PageResult.of(page);
    }

    public void deleteByIds(java.util.List<Long> ids) {
        if (ids != null && !ids.isEmpty()) {
            loginLogMapper.deleteBatchIds(ids);
        }
    }

    public void clean() {
        loginLogMapper.delete(new LambdaQueryWrapper<>());
    }
}
