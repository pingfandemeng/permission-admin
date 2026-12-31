package com.example.permission.modules.workflow.dto;

import lombok.Data;

@Data
public class WfActionDTO {
    private String opinion;
    private String reason;
    private String requestId;
    private Integer formRevision;
    private java.util.Map<String, Object> formPatch;
}
