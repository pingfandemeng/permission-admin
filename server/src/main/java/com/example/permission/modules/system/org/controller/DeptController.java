package com.example.permission.modules.system.org.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.system.org.dto.DeptDTO;
import com.example.permission.modules.system.org.entity.SysDept;
import com.example.permission.modules.system.org.service.OrgService;
import com.example.permission.modules.system.org.vo.DeptTreeVO;
import com.example.permission.modules.system.user.entity.SysUser;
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

import java.util.List;

@Tag(name = "08-组织架构")
@RestController
@RequestMapping("/system/depts")
@RequiredArgsConstructor
public class DeptController {

    private final OrgService orgService;

    @GetMapping
    @PreAuthorize("@ss.hasPermi('system:dept:list')")
    public R<List<DeptTreeVO>> tree() {
        return R.ok(orgService.deptTree());
    }

    @GetMapping("/options")
    @PreAuthorize("@ss.hasAnyPermi('system:dept:list','system:user:list','system:user:edit','workflow:instance:start','workflow:definition:edit')")
    public R<List<SysDept>> options() {
        return R.ok(orgService.enabledDepts());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:dept:query')")
    public R<SysDept> detail(@PathVariable Long id) {
        return R.ok(orgService.deptDetail(id));
    }

    @GetMapping("/{id}/members")
    @PreAuthorize("@ss.hasPermi('system:dept:query')")
    public R<List<SysUser>> members(@PathVariable Long id) {
        return R.ok(orgService.members(id));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermi('system:dept:add')")
    @OperLog(title = "组织架构", businessType = Constants.BUSINESS_INSERT)
    public R<Long> add(@Validated @RequestBody DeptDTO dto) {
        return R.ok(orgService.addDept(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:dept:edit')")
    @OperLog(title = "组织架构", businessType = Constants.BUSINESS_UPDATE)
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody DeptDTO dto) {
        orgService.updateDept(id, dto);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:dept:remove')")
    @OperLog(title = "组织架构", businessType = Constants.BUSINESS_DELETE)
    public R<Void> delete(@PathVariable Long id) {
        orgService.deleteDept(id);
        return R.ok();
    }
}
