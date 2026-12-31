package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfCc;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.entity.WfTaskHistory;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class WfDetailVO {
    private WfInstance instance;
    private Map<String, Object> formData;
    private Object formSchema;
    private Object processConfig;
    private List<WfTask> tasks;
    private List<WfTaskHistory> histories;
    private List<WfCc> ccList;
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
    private java.util.Map<String, String> fieldAccess;
    private java.util.List<java.util.Map<String, Object>> returnTargets;
    private java.util.List<String> availableActions;
}
