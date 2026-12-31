package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_form_revision")
public class WfFormRevision {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private Integer revisionNo;
    private String nodeRunId;
    private Long submitterId;
    private String formData;
    private String changedKeys;
    private LocalDateTime createTime;
}
