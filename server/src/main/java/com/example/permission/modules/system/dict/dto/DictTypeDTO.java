package com.example.permission.modules.system.dict.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/**
 * 字典类型新增/修改请求
 */
@Data
@Schema(description = "字典类型")
public class DictTypeDTO {

    @NotBlank(message = "字典名称不能为空")
    @Size(max = 64, message = "字典名称不能超过 64 个字符")
    private String dictName;

    @NotBlank(message = "字典类型编码不能为空")
    @Size(max = 64, message = "字典类型编码不能超过 64 个字符")
    @Pattern(regexp = "^[a-z][a-z0-9_]*$", message = "字典类型编码只能包含小写字母、数字、下划线，且以字母开头")
    private String dictType;

    @Schema(description = "状态：0 正常，1 停用")
    private Integer status;

    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;
}
