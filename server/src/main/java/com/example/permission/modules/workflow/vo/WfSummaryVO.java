package com.example.permission.modules.workflow.vo;

import lombok.Data;

@Data
public class WfSummaryVO {
    private long todoCount;
    private long startedRunning;
    private long ccUnread;
    private long messageUnread;
}
