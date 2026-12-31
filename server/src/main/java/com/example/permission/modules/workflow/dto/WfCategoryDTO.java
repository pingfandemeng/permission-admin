package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class WfCategoryDTO {
    private Long parentId;
    @NotBlank(message = "分类名称不能为空")
    @Size(max = 64, message = "分类名称不能超过64个字符")
    private String categoryName;
    @NotBlank(message = "分类编码不能为空")
    @Size(max = 64, message = "分类编码不能超过64个字符")
    private String categoryCode;
    @Size(max = 128, message = "图标不能超过128个字符")
    private String icon;
    @Size(max = 20, message = "颜色不能超过20个字符")
    private String color;
    private Integer sort;
    private Integer status;
    @Size(max = 500, message = "描述不能超过500个字符")
    private String description;
    @Size(max = 255, message = "备注不能超过255个字符")
    private String remark;
}
