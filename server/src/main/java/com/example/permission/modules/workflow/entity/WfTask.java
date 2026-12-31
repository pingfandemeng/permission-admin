package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_task")
public class WfTask {
    @TableId(value = "id", type = IdType.AUTO)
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
    @Version
    private Integer lockVersion;
    private String extData;
    @TableField(fill = FieldFill.INSERT)
    private String createBy;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updateBy;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(exist = false)
    private String instanceNo;
    @TableField(exist = false)
    private String title;
    @TableField(exist = false)
    private String starterName;
    @TableField(exist = false)
    private String processName;
}
