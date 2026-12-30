package com.example.permission.modules.system.role.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.system.role.dto.RoleAddDTO;
import com.example.permission.modules.system.role.dto.RoleMenuDTO;
import com.example.permission.modules.system.role.dto.RoleQuery;
import com.example.permission.modules.system.role.dto.RoleUpdateDTO;
import com.example.permission.modules.system.role.vo.RoleVO;
import com.example.permission.modules.system.role.service.RoleService;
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

@Tag(name = "03-角色管理")
@RestController
@RequestMapping("/system/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @Operation(summary = "角色分页查询")
    @PreAuthorize("@ss.hasPermi('system:role:list')")
    @GetMapping
    public R<PageResult<RoleVO>> list(@Validated RoleQuery query) {
        return R.ok(roleService.page(query));
    }

    @Operation(summary = "启用角色下拉（新增用户、分配角色或查看角色列表时可用）")
    @PreAuthorize("@ss.hasAnyPermi('system:user:add', 'system:user:assignRole', 'system:role:list')")
    @GetMapping("/options")
    public R<List<RoleVO>> options() {
        return R.ok(roleService.options());
    }

    @Operation(summary = "角色详情")
    @PreAuthorize("@ss.hasPermi('system:role:query')")
    @GetMapping("/{id}")
    public R<RoleVO> detail(@PathVariable Long id) {
        return R.ok(roleService.detail(id));
    }

    @Operation(summary = "新增角色")
    @PreAuthorize("@ss.hasPermi('system:role:add')")
    @OperLog(title = "角色管理", businessType = Constants.BUSINESS_INSERT)
    @PostMapping
    public R<Long> add(@Validated @RequestBody RoleAddDTO dto) {
        return R.ok(roleService.add(dto));
    }

    @Operation(summary = "修改角色")
    @PreAuthorize("@ss.hasPermi('system:role:edit')")
    @OperLog(title = "角色管理", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody RoleUpdateDTO dto) {
        roleService.update(id, dto);
        return R.ok();
    }

    @Operation(summary = "删除角色（逗号分隔ID）")
    @PreAuthorize("@ss.hasPermi('system:role:remove')")
    @OperLog(title = "角色管理", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/{ids}")
    public R<Void> delete(@PathVariable String ids) {
        roleService.deleteByIds(parseIds(ids));
        return R.ok();
    }

    @Operation(summary = "角色已授权的菜单ID列表")
    @PreAuthorize("@ss.hasPermi('system:role:query')")
    @GetMapping("/{id}/menus")
    public R<List<Long>> roleMenus(@PathVariable Long id) {
        return R.ok(roleService.getRoleMenuIds(id));
    }

    @Operation(summary = "分配菜单权限")
    @PreAuthorize("@ss.hasPermi('system:role:assign')")
    @OperLog(title = "角色管理", businessType = Constants.BUSINESS_GRANT)
    @PutMapping("/{id}/menus")
    public R<Void> assignMenus(@PathVariable Long id, @Validated @RequestBody RoleMenuDTO dto) {
        roleService.assignMenus(id, dto);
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
