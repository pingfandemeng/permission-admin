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
    private String icon;
    private String color;
    private Integer sort;
    private Integer status;
    private String description;
    private String remark;
}
