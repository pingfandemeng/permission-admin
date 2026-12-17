package com.example.permission.modules.system.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;

@Data
@Schema(description = "修改状态请求")
public class StatusDTO {

    @NotNull(message = "状态不能为空")
    @Schema(description = "0 正常，1 停用")
    private Integer status;
}
