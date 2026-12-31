package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.Size;
import java.util.Map;

@Data
public class WfResubmitDTO {
    @Size(max = 64, message = "请求标识不能超过64个字符")
    private String requestId;
    @Min(value = 0, message = "表单版本号不能为负数")
    private Integer formRevision;
    private Map<String, Object> formData;
}
