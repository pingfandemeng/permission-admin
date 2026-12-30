package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_definition_version")
public class WfDefinitionVersion {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long definitionId;
    private Integer versionNo;
    private String processKey;
    private String processName;
    private String processConfig;
    private Integer formType;
    private Long formId;
    private String formSnapshot;
    private String businessType;
    private Integer startScope;
    private String startScopeConfig;
    private String advancedConfig;
    private Integer schemaVersion;
    private String versionDesc;
    private Long publishUserId;
    private String publishUserName;
    private LocalDateTime publishTime;
    private LocalDateTime createTime;
}
