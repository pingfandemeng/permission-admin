package com.example.permission.modules.system.user.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.system.user.dto.AssignRoleDTO;
import com.example.permission.modules.system.user.dto.ResetPasswordDTO;
import com.example.permission.modules.system.user.dto.StatusDTO;
import com.example.permission.modules.system.user.dto.UserAddDTO;
import com.example.permission.modules.system.user.dto.UserQuery;
import com.example.permission.modules.system.user.dto.UserUpdateDTO;
import com.example.permission.modules.system.user.service.UserService;
import com.example.permission.modules.system.user.vo.UserVO;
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

@Tag(name = "02-用户管理")
@RestController
@RequestMapping("/system/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "用户分页查询")
    @PreAuthorize("@ss.hasPermi('system:user:list')")
    @GetMapping
    public R<PageResult<UserVO>> list(@Validated UserQuery query) {
        PageResult<UserVO> result = userService.page(query);
        userService.fillRoleNames(result.getRows());
        return R.ok(result);
    }

    @Operation(summary = "用户详情")
    @PreAuthorize("@ss.hasPermi('system:user:query')")
    @GetMapping("/{id}")
    public R<UserVO> detail(@PathVariable Long id) {
        return R.ok(userService.detail(id));
    }

    @Operation(summary = "新增用户")
    @PreAuthorize("@ss.hasPermi('system:user:add')")
    @OperLog(title = "用户管理", businessType = Constants.BUSINESS_INSERT)
    @PostMapping
    public R<Long> add(@Validated @RequestBody UserAddDTO dto) {
        return R.ok(userService.add(dto));
    }

    @Operation(summary = "修改用户")
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @OperLog(title = "用户管理", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody UserUpdateDTO dto) {
        userService.update(id, dto);
        return R.ok();
    }

    @Operation(summary = "删除用户（逗号分隔ID）")
    @PreAuthorize("@ss.hasPermi('system:user:remove')")
    @OperLog(title = "用户管理", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/{ids}")
    public R<Void> delete(@PathVariable String ids) {
        userService.deleteByIds(parseIds(ids));
        return R.ok();
    }

    @Operation(summary = "启用/停用用户")
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @OperLog(title = "用户管理", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/{id}/status")
    public R<Void> updateStatus(@PathVariable Long id, @Validated @RequestBody StatusDTO dto) {
        userService.updateStatus(id, dto.getStatus());
        return R.ok();
    }

    @Operation(summary = "重置密码")
    @PreAuthorize("@ss.hasPermi('system:user:resetPwd')")
    @OperLog(title = "用户管理", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/{id}/password")
    public R<Void> resetPassword(@PathVariable Long id, @Validated @RequestBody ResetPasswordDTO dto) {
        userService.resetPassword(id, dto);
        return R.ok();
    }

    @Operation(summary = "解锁账号（清除登录失败锁定）")
    @PreAuthorize("@ss.hasPermi('system:user:unlock')")
    @OperLog(title = "用户管理", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/{id}/unlock")
    public R<Void> unlock(@PathVariable Long id) {
        userService.unlock(id);
        return R.ok();
    }

    @Operation(summary = "分配角色")
    @PreAuthorize("@ss.hasPermi('system:user:assignRole')")
    @OperLog(title = "用户管理", businessType = Constants.BUSINESS_GRANT)
    @PutMapping("/{id}/roles")
    public R<Void> assignRoles(@PathVariable Long id, @Validated @RequestBody AssignRoleDTO dto) {
        userService.assignRoles(id, dto);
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
