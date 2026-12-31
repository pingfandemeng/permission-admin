package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfTask;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 审批任务 VO（不含 lockVersion/extData 等内部字段）
 */
@Data
public class WfTaskVO {
    private Long id;
    private String taskNo;
    private Long instanceId;
    private String nodeId;
    private String nodeName;
    private String nodeRunId;
    private Integer taskType;
    private Integer approvalMode;
    private Integer assigneeType;
    private Long assigneeId;
    private String assigneeName;
    private Long originalAssigneeId;
    private String originalAssigneeName;
    private Long sourceRoleId;
    private Long parentTaskId;
    private Long delegateId;
    private Long signGroupId;
    private Integer slotNo;
    private Integer assignmentNo;
    private Integer sequenceNo;
    private Integer status;
    private Integer result;
    private String opinion;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime receiveTime;
    private LocalDateTime readTime;
    private LocalDateTime handleTime;
    private LocalDateTime dueTime;
    private LocalDateTime remindBeforeTime;
    private Integer remindStage;
    private Long duration;
    private Integer urgeCount;
    private LocalDateTime lastUrgeTime;
    private String cancelReason;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;
    private String instanceNo;
    private String title;
    private String starterName;
    private String processName;

    public static WfTaskVO from(WfTask entity) {
        if (entity == null) {
            return null;
        }
        WfTaskVO vo = new WfTaskVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
