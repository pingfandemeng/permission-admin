package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_task_history")
public class WfTaskHistory {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private Long taskId;
    private String nodeId;
    private String nodeName;
    private String nodeRunId;
    private String actionType;
    private Integer operatorType;
    private Long operatorId;
    private String operatorName;
    private Long targetUserId;
    private String targetUserName;
    private String targetNodeId;
    private String targetNodeName;
    private Integer beforeStatus;
    private Integer afterStatus;
    private String opinion;
    private String reason;
    private String formSnapshot;
    private String actionDetail;
    private String requestId;
    private Integer actionSeq;
    private LocalDateTime operateTime;
    private Long duration;
    private String ipAddress;
    private LocalDateTime createTime;
}
