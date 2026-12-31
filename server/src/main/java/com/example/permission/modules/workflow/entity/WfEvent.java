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
@TableName("wf_event")
public class WfEvent {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String eventNo;
    private Long instanceId;
    private Long taskId;
    private Long historyId;
    private String eventType;
    private String businessType;
    private String businessId;
    private String handlerKey;
    private String eventData;
    private String resultData;
    private Integer status;
    private Integer retryCount;
    private Integer maxRetryCount;
    private LocalDateTime nextRetryTime;
    private LocalDateTime lastExecuteTime;
    private LocalDateTime completeTime;
    private String errorMsg;
    private String idempotentKey;
    private String lockOwner;
    private LocalDateTime lockExpireTime;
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
