package com.example.permission.modules.system.config.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/**
 * 参数配置新增/修改请求
 */
@Data
@Schema(description = "参数配置")
public class ConfigDTO {

    @NotBlank(message = "参数名称不能为空")
    @Size(max = 64, message = "参数名称不能超过 64 个字符")
    private String configName;

    @NotBlank(message = "参数键名不能为空")
    @Size(max = 64, message = "参数键名不能超过 64 个字符")
    @Pattern(regexp = "^[a-zA-Z][a-zA-Z0-9_.-]*$", message = "参数键名只能包含字母、数字、点、下划线、横线，且以字母开头")
    private String configKey;

    @NotBlank(message = "参数键值不能为空")
    @Size(max = 255, message = "参数键值不能超过 255 个字符")
    private String configValue;

    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;
}
