package com.example.permission.modules.system.role.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RoleQuery extends PageQuery {

    /** 角色名称（模糊） */
    private String roleName;

    /** 角色标识（模糊） */
    private String roleKey;

    /** 状态：0 正常，1 停用 */
    private Integer status;
}
