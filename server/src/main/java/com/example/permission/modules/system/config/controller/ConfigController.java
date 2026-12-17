package com.example.permission.modules.system.config.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.config.dto.ConfigDTO;
import com.example.permission.modules.system.config.dto.ConfigQuery;
import com.example.permission.modules.system.config.entity.SysConfig;
import com.example.permission.modules.system.config.service.ConfigService;
import com.example.permission.modules.system.log.aspect.OperLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Tag(name = "08-参数配置")
@RestController
@RequestMapping("/system/configs")
@RequiredArgsConstructor
public class ConfigController {

    private final ConfigService configService;

    @Operation(summary = "参数分页查询")
    @PreAuthorize("@ss.hasPermi('system:config:list')")
    @GetMapping
    public R<PageResult<SysConfig>> list(@Validated ConfigQuery query) {
        return R.ok(configService.page(query));
    }

    @Operation(summary = "参数详情")
    @PreAuthorize("@ss.hasPermi('system:config:query')")
    @GetMapping("/{id}")
    public R<SysConfig> detail(@PathVariable Long id) {
        return R.ok(configService.detail(id));
    }

    @Operation(summary = "新增参数")
    @PreAuthorize("@ss.hasPermi('system:config:add')")
    @OperLog(title = "参数配置", businessType = Constants.BUSINESS_INSERT)
    @PostMapping
    public R<Long> add(@Validated @RequestBody ConfigDTO dto) {
        return R.ok(configService.add(dto));
    }

    @Operation(summary = "修改参数")
    @PreAuthorize("@ss.hasPermi('system:config:edit')")
    @OperLog(title = "参数配置", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody ConfigDTO dto) {
        configService.update(id, dto);
        return R.ok();
    }

    @Operation(summary = "删除参数（逗号分隔ID）")
    @PreAuthorize("@ss.hasPermi('system:config:remove')")
    @OperLog(title = "参数配置", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/{ids}")
    public R<Void> delete(@PathVariable String ids) {
        configService.deleteByIds(parseIds(ids));
        return R.ok();
    }

    private List<Long> parseIds(String ids) {
        List<Long> list = new ArrayList<>();
        if (ids == null || ids.trim().isEmpty()) {
            return list;
        }
        Arrays.stream(ids.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(s -> {
            try {
                list.add(Long.valueOf(s));
            } catch (NumberFormatException ignored) {
            }
        });
        return list;
    }
}
