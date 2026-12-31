package com.example.permission.modules.system.log.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.modules.system.log.dto.OperLogQuery;
import com.example.permission.modules.system.log.entity.SysOperLog;
import com.example.permission.modules.system.log.mapper.OperLogMapper;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.time.format.DateTimeFormatter;

/**
 * 操作日志业务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperLogService {

    private final OperLogMapper operLogMapper;

    @Async("logExecutor")
    public void saveAsync(SysOperLog record) {
        try {
            operLogMapper.insert(record);
        } catch (Exception e) {
            log.warn("异步保存操作日志失败: {}", e.getMessage());
        }
    }

    public PageResult<SysOperLog> page(OperLogQuery query) {
        LambdaQueryWrapper<SysOperLog> wrapper = new LambdaQueryWrapper<>();
        LoginUser login = SecurityUtils.getLoginUser();
        boolean superAdmin = isSuperAdmin(login);
        if (superAdmin) {
            if (query.getOperName() != null && !query.getOperName().trim().isEmpty()) {
                wrapper.like(SysOperLog::getOperName, query.getOperName().trim());
            }
        } else {
            // 非超级管理员只能查看本人的操作日志，忽略操作人筛选条件
            if (login == null) {
                return PageResult.of(Collections.<SysOperLog>emptyList(), 0);
            }
            wrapper.eq(SysOperLog::getOperId, login.getUserId());
        }
        if (query.getTitle() != null && !query.getTitle().trim().isEmpty()) {
            wrapper.like(SysOperLog::getTitle, query.getTitle().trim());
        }
        if (query.getBusinessType() != null) {
            wrapper.eq(SysOperLog::getBusinessType, query.getBusinessType());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysOperLog::getStatus, query.getStatus());
        }
        try {
            if (query.getBeginTime() != null && !query.getBeginTime().isEmpty()) {
                wrapper.ge(SysOperLog::getOperTime, LocalDate.parse(query.getBeginTime(), DateTimeFormatter.ISO_DATE).atStartOfDay());
            }
            if (query.getEndTime() != null && !query.getEndTime().isEmpty()) {
                wrapper.lt(SysOperLog::getOperTime, LocalDate.parse(query.getEndTime(), DateTimeFormatter.ISO_DATE).plusDays(1).atStartOfDay());
            }
        } catch (Exception ignored) {
            // 时间格式非法时忽略该条件
        }
        wrapper.orderByDesc(SysOperLog::getId);
        Page<SysOperLog> page = operLogMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return PageResult.of(page);
    }

    public void deleteByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        LoginUser login = SecurityUtils.getLoginUser();
        if (isSuperAdmin(login)) {
            operLogMapper.deleteBatchIds(ids);
            return;
        }
        if (login == null) {
            return;
        }
        // 非超级管理员只能删除本人的日志
        operLogMapper.delete(new LambdaQueryWrapper<SysOperLog>()
                .in(SysOperLog::getId, ids)
                .eq(SysOperLog::getOperId, login.getUserId()));
    }

    /**
     * 清空日志：操作日志无 deleted 字段（物理删），分批删除避免大表一次性 DELETE 长时间锁表
     */
    public void clean() {
        LoginUser login = SecurityUtils.getLoginUser();
        if (!isSuperAdmin(login)) {
            if (login != null) {
                // 非超级管理员只能清空本人的日志
                operLogMapper.delete(new LambdaQueryWrapper<SysOperLog>().eq(SysOperLog::getOperId, login.getUserId()));
            }
            return;
        }
        while (true) {
            List<SysOperLog> batch = operLogMapper.selectList(new LambdaQueryWrapper<SysOperLog>()
                    .select(SysOperLog::getId)
                    .orderByAsc(SysOperLog::getId)
                    .last("LIMIT 1000"));
            if (batch.isEmpty()) {
                break;
            }
            operLogMapper.deleteBatchIds(batch.stream().map(SysOperLog::getId).collect(Collectors.toList()));
        }
    }

    private boolean isSuperAdmin(LoginUser login) {
        return login != null && login.getPermissions() != null
                && login.getPermissions().contains(Constants.ALL_PERMISSION);
    }
}
