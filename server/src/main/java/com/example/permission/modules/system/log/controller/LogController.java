package com.example.permission.modules.system.log.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.system.log.dto.LoginLogQuery;
import com.example.permission.modules.system.log.dto.OperLogQuery;
import com.example.permission.modules.system.log.entity.SysLoginLog;
import com.example.permission.modules.system.log.entity.SysOperLog;
import com.example.permission.modules.system.log.service.LoginLogService;
import com.example.permission.modules.system.log.service.OperLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;

/**
 * 日志接口：操作日志 + 登录日志
 */
@Tag(name = "05-日志管理")
@RestController
@RequestMapping("/system")
@RequiredArgsConstructor
public class LogController {

    private final OperLogService operLogService;
    private final LoginLogService loginLogService;

    // ---------------- 操作日志 ----------------

    @Operation(summary = "操作日志分页")
    @PreAuthorize("@ss.hasPermi('system:log:list')")
    @GetMapping("/oper-logs")
    public R<PageResult<SysOperLog>> operLogs(@Validated OperLogQuery query) {
        return R.ok(operLogService.page(query));
    }

    @Operation(summary = "删除操作日志（逗号分隔ID）")
    @PreAuthorize("@ss.hasPermi('system:log:remove')")
    @OperLog(title = "操作日志", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/oper-logs/{ids}")
    public R<Void> deleteOperLogs(@PathVariable String ids) {
        operLogService.deleteByIds(parseIds(ids));
        return R.ok();
    }

    @Operation(summary = "清空操作日志")
    @PreAuthorize("@ss.hasPermi('system:log:remove')")
    @OperLog(title = "操作日志", businessType = Constants.BUSINESS_CLEAN)
    @DeleteMapping("/oper-logs/clean")
    public R<Void> cleanOperLogs() {
        operLogService.clean();
        return R.ok();
    }

    // ---------------- 登录日志 ----------------

    @Operation(summary = "登录日志分页")
    @PreAuthorize("@ss.hasPermi('system:loginlog:list')")
    @GetMapping("/login-logs")
    public R<PageResult<SysLoginLog>> loginLogs(@Validated LoginLogQuery query) {
        return R.ok(loginLogService.page(query));
    }

    @Operation(summary = "删除登录日志（逗号分隔ID）")
    @PreAuthorize("@ss.hasPermi('system:loginlog:remove')")
    @OperLog(title = "登录日志", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/login-logs/{ids}")
    public R<Void> deleteLoginLogs(@PathVariable String ids) {
        loginLogService.deleteByIds(parseIds(ids));
        return R.ok();
    }

    @Operation(summary = "清空登录日志")
    @PreAuthorize("@ss.hasPermi('system:loginlog:remove')")
    @OperLog(title = "登录日志", businessType = Constants.BUSINESS_CLEAN)
    @DeleteMapping("/login-logs/clean")
    public R<Void> cleanLoginLogs() {
        loginLogService.clean();
        return R.ok();
    }

    private java.util.List<Long> parseIds(String ids) {
        java.util.List<Long> list = new java.util.ArrayList<>();
        if (ids == null || ids.trim().isEmpty()) {
            return list;
        }
        Arrays.stream(ids.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .forEach(s -> {
                    try {
                        list.add(Long.valueOf(s));
                    } catch (NumberFormatException ignored) {
                    }
                });
        return list;
    }
}
