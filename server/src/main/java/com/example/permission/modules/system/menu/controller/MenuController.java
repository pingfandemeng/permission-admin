package com.example.permission.modules.system.menu.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.system.menu.dto.MenuDTO;
import com.example.permission.modules.system.menu.entity.SysMenu;
import com.example.permission.modules.system.menu.service.MenuManageService;
import com.example.permission.modules.system.menu.service.MenuService;
import com.example.permission.modules.system.menu.vo.MenuTreeVO;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "04-菜单管理")
@RestController
@RequestMapping("/system/menus")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;
    private final MenuManageService menuManageService;

    @Operation(summary = "菜单树（管理页）")
    @PreAuthorize("@ss.hasPermi('system:menu:list')")
    @GetMapping
    public R<List<MenuTreeVO>> list(@RequestParam(required = false) String menuName,
                                    @RequestParam(required = false) Integer status) {
        return R.ok(menuService.getAllMenuTree(menuName, status));
    }

    @Operation(summary = "菜单详情")
    @PreAuthorize("@ss.hasPermi('system:menu:query')")
    @GetMapping("/{id}")
    public R<SysMenu> detail(@PathVariable Long id) {
        return R.ok(menuManageService.detail(id));
    }

    @Operation(summary = "新增菜单")
    @PreAuthorize("@ss.hasPermi('system:menu:add')")
    @OperLog(title = "菜单管理", businessType = Constants.BUSINESS_INSERT)
    @PostMapping
    public R<Long> add(@Validated @RequestBody MenuDTO dto) {
        return R.ok(menuManageService.add(dto));
    }

    @Operation(summary = "修改菜单")
    @PreAuthorize("@ss.hasPermi('system:menu:edit')")
    @OperLog(title = "菜单管理", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody MenuDTO dto) {
        menuManageService.update(id, dto);
        return R.ok();
    }

    @Operation(summary = "删除菜单")
    @PreAuthorize("@ss.hasPermi('system:menu:remove')")
    @OperLog(title = "菜单管理", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        menuManageService.delete(id);
        return R.ok();
    }
}
