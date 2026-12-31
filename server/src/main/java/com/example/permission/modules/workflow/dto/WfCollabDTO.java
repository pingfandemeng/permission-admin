package com.example.permission.modules.workflow.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class WfCollabDTO {
    private String opinion;
    private String reason;
    private String requestId;
    private Integer taskVersion;
    private Integer formRevision;
    private Map<String, Object> formPatch;
    private Long targetUserId;
    private String targetNodeId;
    private String signType;
    private List<Long> userIds;
}
