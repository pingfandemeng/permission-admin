package com.example.permission.modules.system.role.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/**
 * 角色修改请求
 */
@Data
@Schema(description = "角色修改")
public class RoleUpdateDTO {

    @NotBlank(message = "角色名称不能为空")
    @Size(max = 32, message = "角色名称不能超过 32 个字符")
    private String roleName;

    @NotBlank(message = "角色标识不能为空")
    @Pattern(regexp = "^[a-zA-Z0-9_]{2,32}$", message = "角色标识只能包含字母、数字、下划线，长度 2~32")
    private String roleKey;

    private Integer sort;

    private Integer status;

    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;
}
