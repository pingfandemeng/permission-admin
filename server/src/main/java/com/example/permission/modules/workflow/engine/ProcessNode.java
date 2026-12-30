package com.example.permission.modules.workflow.engine;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 流程节点配置
 */
@Data
public class ProcessNode {

    private String id;
    private String type;
    private String name;
    private String next;
    /** user / role */
    private String assigneeType;
    private List<Long> assigneeIds = new ArrayList<Long>();
    /** or / and / seq */
    private String approvalMode;
    private List<Long> ccUserIds = new ArrayList<Long>();
    private List<ProcessBranch> branches = new ArrayList<ProcessBranch>();
}
