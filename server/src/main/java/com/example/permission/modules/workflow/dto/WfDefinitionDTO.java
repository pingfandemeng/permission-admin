package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class WfDefinitionDTO {
    @NotNull(message = "流程分类不能为空")
    private Long categoryId;
    @NotBlank(message = "流程名称不能为空")
    @Size(max = 100, message = "流程名称不能超过100个字符")
    private String processName;
    @NotBlank(message = "流程标识不能为空")
    @Size(max = 64, message = "流程标识不能超过64个字符")
    private String processKey;
    @Size(max = 500, message = "说明不能超过500个字符")
    private String description;
    private Integer formType;
    private Long formId;
    @Size(max = 64, message = "业务类型不能超过64个字符")
    private String businessType;
    private Object draftConfig;
    private Integer startScope;
    private Object startScopeConfig;
    private Object advancedConfig;
    private Integer sort;
    private Integer status;
    @Size(max = 255, message = "备注不能超过255个字符")
    private String remark;
}
