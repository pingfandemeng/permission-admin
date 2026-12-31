package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfForm;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 流程表单 VO（不含 lockVersion 等内部字段）
 */
@Data
public class WfFormVO {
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
    private String remark;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;

    public static WfFormVO from(WfForm entity) {
        if (entity == null) {
            return null;
        }
        WfFormVO vo = new WfFormVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
