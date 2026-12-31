package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.util.Map;

@Data
public class WfStartDTO {
    @NotNull(message = "流程定义不能为空")
    private Long definitionId;
    private String title;
    private String requestId;
    private Integer priority;
    private Map<String, Object> formData;
    private Long definitionVersionId;
}
