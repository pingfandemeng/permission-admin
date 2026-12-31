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
    @Size(max = 255, message = "业务表单组件路径不能超过255个字符")
    private String componentPath;
    @Size(max = 64, message = "业务类型不能超过64个字符")
    private String businessType;
    @Size(max = 500, message = "描述不能超过500个字符")
    private String description;
    private Integer sort;
    private Integer status;
    @Size(max = 255, message = "备注不能超过255个字符")
    private String remark;
}
