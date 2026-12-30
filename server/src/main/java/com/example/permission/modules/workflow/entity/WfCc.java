package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_cc")
public class WfCc {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private String nodeId;
    private String nodeName;
    private String nodeRunId;
    private Long ccUserId;
    private String ccUserName;
    private Long senderId;
    private String senderName;
    private Integer ccType;
    private String ccReason;
    private Integer isRead;
    private LocalDateTime readTime;
    private LocalDateTime ccTime;
    private LocalDateTime createTime;

    @TableField(exist = false)
    private String title;
    @TableField(exist = false)
    private String instanceNo;
    @TableField(exist = false)
    private String starterName;
    @TableField(exist = false)
    private Integer instanceStatus;
}
