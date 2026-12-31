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
@TableName("wf_node_instance")
public class WfNodeInstance {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private String nodeRunId;
    private String nodeId;
    private String nodeName;
    private String nodeType;
    private String parentRunId;
    private String previousRunIds;
    private String branchId;
    private Integer executionNo;
    private Integer approvalMode;
    private Integer totalCount;
    private Integer approvedCount;
    private Integer rejectedCount;
    private Integer requiredCount;
    private Integer status;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long duration;
    @Version
    private Integer lockVersion;
    @TableField(fill = FieldFill.INSERT)
    private String createBy;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updateBy;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
