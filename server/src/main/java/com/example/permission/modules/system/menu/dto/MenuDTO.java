package com.example.permission.modules.system.menu.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/**
 * 菜单新增/修改请求：按 menuType 动态校验字段（在 Service 里做）
 * M 目录：必须有 path
 * C 菜单：必须有 path + component
 * F 按钮：必须有 perms
 */
@Data
@Schema(description = "菜单新增/修改")
public class MenuDTO {

    private Long parentId = 0L;

    @NotBlank(message = "菜单名称不能为空")
    @Size(max = 32, message = "菜单名称不能超过 32 个字符")
    private String menuName;

    @NotBlank(message = "菜单类型不能为空")
    @Pattern(regexp = "^[MCF]$", message = "菜单类型只能是 M/C/F")
    private String menuType;

    @Size(max = 128, message = "路由地址不能超过 128 个字符")
    private String path;

    @Size(max = 128, message = "组件路径不能超过 128 个字符")
    private String component;

    @Size(max = 100, message = "权限标识不能超过 100 个字符")
    private String perms;

    @Size(max = 64, message = "图标不能超过 64 个字符")
    private String icon;

    private Integer sort = 0;

    private Integer visible = 0;

    private Integer status = 0;
}
