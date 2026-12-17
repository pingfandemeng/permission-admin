package com.example.permission.modules.system.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.util.List;

@Data
@Schema(description = "分配角色请求")
public class AssignRoleDTO {

    @NotEmpty(message = "请至少选择一个角色")
    private List<Long> roleIds;
}
