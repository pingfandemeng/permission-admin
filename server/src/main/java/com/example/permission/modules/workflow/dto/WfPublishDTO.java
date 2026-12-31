package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.Size;

@Data
public class WfPublishDTO {
    @Size(max = 500, message = "版本说明不能超过500个字符")
    private String versionDesc;
}
