package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.example.permission.common.core.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("wf_form")
public class WfForm extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String formName;
    private String formKey;
    private Integer formType;
    private String formSchema;
    private String formOptions;
    private String validateRules;
    private String defaultValues;
    private String componentPath;
    private String businessType;
    private Integer formVersion;
    private String description;
    private Integer sort;
    private Integer status;
    @Version
    private Integer lockVersion;
    private String remark;
}
