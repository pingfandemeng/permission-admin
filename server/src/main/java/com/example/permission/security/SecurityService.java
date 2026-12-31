package com.example.permission.security;

import com.example.permission.common.constant.Constants;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

/**
 * 权限表达式 Bean：Bean 名固定为 ss，供 @PreAuthorize("@ss.hasPermi('system:user:add')") 使用。
 * 所有权限判断逻辑只在这里，超管通配、权限匹配不散落各处。
 */
@Service("ss")
public class SecurityService {

    /**
     * 是否拥有指定权限
     */
    public boolean hasPermi(String permission) {
        if (permission == null || permission.isEmpty()) {
            return false;
        }
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || loginUser.getPermissions() == null) {
            return false;
        }
        Set<String> perms = new HashSet<>(loginUser.getPermissions());
        return perms.contains(Constants.ALL_PERMISSION) || perms.contains(permission);
    }

    /**
     * 是否拥有任意一个权限
     */
    public boolean hasAnyPermi(String... permissions) {
        if (permissions == null || permissions.length == 0) {
            return false;
        }
        for (String permission : permissions) {
            if (hasPermi(permission)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 是否拥有指定角色
     */
    public boolean hasRole(String roleKey) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        return loginUser != null && loginUser.getRoles() != null && loginUser.getRoles().contains(roleKey);
    }

    /**
     * 是否超级管理员
     */
    public boolean isAdmin() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        return loginUser != null && loginUser.isAdmin();
    }
}
