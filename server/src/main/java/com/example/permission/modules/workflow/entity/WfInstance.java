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
@TableName("wf_instance")
public class WfInstance {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String instanceNo;
    private Long definitionId;
    private Long definitionVersionId;
    private String processKey;
    private String processName;
    private Integer versionNo;
    private String title;
    private String summary;
    private String businessType;
    private String businessId;
    private String businessNo;
    private String formData;
    private Integer formRevision;
    private Long starterId;
    private String starterName;
    private Long starterDeptId;
    private String starterDeptName;
    private String currentNodeId;
    private String currentNodeName;
    private String currentNodeRunId;
    private Integer status;
    private Integer priority;
    private Integer businessStatus;
    private Integer submitCount;
    private String requestId;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime dueTime;
    private Long duration;
    private String endReason;
    private String errorMsg;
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
}
