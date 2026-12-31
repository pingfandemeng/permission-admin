package com.example.permission.modules.workflow.engine;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 流程节点配置
 */
@Data
public class ProcessNode {

    private String id;
    private String type;
    private String name;
    private String next;
    /** user / role / deptLeader / parentLeader / nLevelLeader / specifiedDeptLeader / deptPost */
    private String assigneeType;
    private List<Long> assigneeIds = new ArrayList<Long>();
    private Long deptId;
    private Long postId;
    private Integer leaderLevel;
    /** or / and / seq */
    private String approvalMode;
    private List<Long> ccUserIds = new ArrayList<Long>();
    private List<ProcessBranch> branches = new ArrayList<ProcessBranch>();
    private Boolean allowReturn;
    private Boolean allowTransfer;
    private Boolean allowAddSign;
    private Boolean allowDelegate;
    private Integer dueHours;
    private Integer remindBeforeHours;
    private Integer escalateAfterHours;
    /** fieldKey -> hidden / readonly / edit */
    private Map<String, String> fieldAccess = new LinkedHashMap<String, String>();
}
