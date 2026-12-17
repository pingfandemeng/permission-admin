package com.example.permission.modules.system.dict.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 字典数据新增/修改请求
 */
@Data
@Schema(description = "字典数据")
public class DictDataDTO {

    @NotBlank(message = "字典类型编码不能为空")
    @Size(max = 64, message = "字典类型编码不能超过 64 个字符")
    private String dictType;

    @NotBlank(message = "显示标签不能为空")
    @Size(max = 64, message = "显示标签不能超过 64 个字符")
    private String dictLabel;

    @NotBlank(message = "存储值不能为空")
    @Size(max = 64, message = "存储值不能超过 64 个字符")
    private String dictValue;

    @Schema(description = "排序（升序）")
    private Integer sort;

    @Schema(description = "状态：0 正常，1 停用")
    private Integer status;

    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;
}
