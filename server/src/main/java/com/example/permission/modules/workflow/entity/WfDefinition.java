package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.example.permission.common.core.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wf_definition")
public class WfDefinition extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long categoryId;
    private String processName;
    private String processKey;
    private String icon;
    private String color;
    private String description;
    private Integer formType;
    private Long formId;
    private String businessType;
    private String draftConfig;
    private Integer startScope;
    private String startScopeConfig;
    private String managerConfig;
    private String advancedConfig;
    private Integer currentVersion;
    private Long currentVersionId;
    private Integer publishStatus;
    private LocalDateTime publishTime;
    private Integer sort;
    private Integer status;
    @Version
    private Integer lockVersion;
    private String remark;
}
