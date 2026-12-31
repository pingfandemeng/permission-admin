package com.example.permission.modules.workflow.dto;

import lombok.Data;

import java.util.Map;

@Data
public class WfActionDTO {
    private String opinion;
    private String reason;
    private String requestId;
    private Integer formRevision;
    private Map<String, Object> formPatch;
}
