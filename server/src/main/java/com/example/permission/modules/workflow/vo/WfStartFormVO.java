package com.example.permission.modules.workflow.vo;

import lombok.Data;

import java.util.Map;

@Data
public class WfStartFormVO {
    private Long id;
    private String processName;
    private String processKey;
    private String businessType;
    private Integer formType;
    private Long definitionVersionId;
    private Object formSchema;
    private Map<String, String> fieldAccess;
    private Object draftConfig;
}
