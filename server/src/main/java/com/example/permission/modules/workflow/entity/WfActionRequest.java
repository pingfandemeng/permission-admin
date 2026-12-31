package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_action_request")
public class WfActionRequest {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private Long operatorId;
    private String requestId;
    private String actionType;
    private String payloadHash;
    private String resultJson;
    private LocalDateTime createTime;
}
