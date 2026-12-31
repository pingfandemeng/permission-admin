package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfTaskHistory;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 审批历史 VO（不含 requestId 等内部字段）
 */
@Data
public class WfTaskHistoryVO {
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
    private Integer actionSeq;
    private LocalDateTime operateTime;
    private Long duration;
    private String ipAddress;
    private LocalDateTime createTime;

    public static WfTaskHistoryVO from(WfTaskHistory entity) {
        if (entity == null) {
            return null;
        }
        WfTaskHistoryVO vo = new WfTaskHistoryVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
