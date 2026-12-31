package com.example.permission.modules.system.log.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.modules.system.log.dto.LoginLogQuery;
import com.example.permission.modules.system.log.entity.SysLoginLog;
import com.example.permission.modules.system.log.mapper.LoginLogMapper;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;

/**
 * 登录日志业务
 */
@Service
@RequiredArgsConstructor
public class LoginLogService {

    private final LoginLogMapper loginLogMapper;

    public PageResult<SysLoginLog> page(LoginLogQuery query) {
        LambdaQueryWrapper<SysLoginLog> wrapper = new LambdaQueryWrapper<>();
        LoginUser login = SecurityUtils.getLoginUser();
        boolean superAdmin = isSuperAdmin(login);
        if (superAdmin) {
            if (query.getUsername() != null && !query.getUsername().trim().isEmpty()) {
                wrapper.like(SysLoginLog::getUsername, query.getUsername().trim());
            }
        } else {
            // 非超级管理员只能查看本人的登录日志，忽略账号筛选条件
            if (login == null) {
                return PageResult.of(Collections.<SysLoginLog>emptyList(), 0);
            }
            wrapper.eq(SysLoginLog::getUsername, login.getUsername());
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

    public void deleteByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        LoginUser login = SecurityUtils.getLoginUser();
        if (isSuperAdmin(login)) {
            loginLogMapper.deleteBatchIds(ids);
            return;
        }
        if (login == null) {
            return;
        }
        // 非超级管理员只能删除本人的登录日志
        loginLogMapper.delete(new LambdaQueryWrapper<SysLoginLog>()
                .in(SysLoginLog::getId, ids)
                .eq(SysLoginLog::getUsername, login.getUsername()));
    }

    public void clean() {
        LoginUser login = SecurityUtils.getLoginUser();
        if (isSuperAdmin(login)) {
            loginLogMapper.delete(new LambdaQueryWrapper<>());
            return;
        }
        if (login != null) {
            // 非超级管理员只能清空本人的登录日志
            loginLogMapper.delete(new LambdaQueryWrapper<SysLoginLog>().eq(SysLoginLog::getUsername, login.getUsername()));
        }
    }

    private boolean isSuperAdmin(LoginUser login) {
        return login != null && login.getPermissions() != null
                && login.getPermissions().contains(Constants.ALL_PERMISSION);
    }
}
