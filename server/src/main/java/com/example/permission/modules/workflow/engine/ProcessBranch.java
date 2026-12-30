package com.example.permission.modules.workflow.engine;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 条件分支
 */
@Data
public class ProcessBranch {

    private String id;
    private String name;
    private Integer priority;
    private Boolean defaultBranch;
    /** and / or */
    private String logic;
    private List<ProcessCondition> conditions = new ArrayList<ProcessCondition>();
    private String next;
}
