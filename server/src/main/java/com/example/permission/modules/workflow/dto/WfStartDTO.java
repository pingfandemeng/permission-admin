package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.Map;

@Data
public class WfStartDTO {
    @NotNull(message = "流程定义不能为空")
    private Long definitionId;
    @Size(max = 200, message = "标题不能超过200个字符")
    private String title;
    @Size(max = 64, message = "请求标识不能超过64个字符")
    private String requestId;
    @Min(value = 0, message = "优先级不能为负数")
    private Integer priority;
    private Map<String, Object> formData;
    private Long definitionVersionId;
}
