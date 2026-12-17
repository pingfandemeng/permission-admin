package com.example.permission.modules.system.role.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 用户-角色名（批量查询用户列表角色用，避免逐行查询）
 */
@Data
public class UserRoleNameVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;
    private String roleName;
}
