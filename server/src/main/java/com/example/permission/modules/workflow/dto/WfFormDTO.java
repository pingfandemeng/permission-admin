package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class WfFormDTO {
    @NotBlank(message = "表单名称不能为空")
    @Size(max = 100, message = "表单名称不能超过100个字符")
    private String formName;
    @NotBlank(message = "表单标识不能为空")
    @Size(max = 64, message = "表单标识不能超过64个字符")
    private String formKey;
    private Integer formType;
    private Object formSchema;
    private String componentPath;
    private String businessType;
    private String description;
    private Integer sort;
    private Integer status;
    private String remark;
}
