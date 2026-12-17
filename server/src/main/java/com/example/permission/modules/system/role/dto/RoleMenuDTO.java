package com.example.permission.modules.system.role.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;
import java.util.List;

/**
 * 角色授权请求
 */
@Data
@Schema(description = "角色分配菜单权限")
public class RoleMenuDTO {

    @NotNull(message = "menuIds 不能为空（传空数组表示清空权限）")
    @Schema(description = "菜单ID列表，包含半选父节点")
    private List<Long> menuIds;
}
