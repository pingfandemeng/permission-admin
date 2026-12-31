package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_sign_group")
public class WfSignGroup {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private String nodeRunId;
    private Long parentTaskId;
    private String signType;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
