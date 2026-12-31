package com.example.permission.modules.workflow.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class WfDetailVO {
    private WfInstanceVO instance;
    private Map<String, Object> formData;
    private Object formSchema;
    private Object processConfig;
    private List<WfTaskVO> tasks;
    private List<WfTaskHistoryVO> histories;
    private List<WfCcVO> ccList;
    private Long myTaskId;
    private boolean canApprove;
    private boolean canWithdraw;
    private boolean canReturn;
    private boolean canTransfer;
    private boolean canAddSign;
    private boolean canUrge;
    private boolean canResubmit;
    private Integer formRevision;
    private Long definitionVersionId;
    private Map<String, String> fieldAccess;
    private List<Map<String, Object>> returnTargets;
    private List<String> availableActions;
}
