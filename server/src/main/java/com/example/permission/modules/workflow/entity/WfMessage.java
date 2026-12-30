package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_message")
public class WfMessage {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String messageNo;
    private Long instanceId;
    private Long taskId;
    private Long ccId;
    private Integer messageType;
    private String title;
    private String content;
    private Long senderId;
    private String senderName;
    private Long receiverId;
    private String receiverName;
    private Integer channel;
    private Integer sendStatus;
    private LocalDateTime sendTime;
    private Integer isRead;
    private LocalDateTime readTime;
    private Integer retryCount;
    private LocalDateTime nextRetryTime;
    private String errorMsg;
    private String dedupKey;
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
