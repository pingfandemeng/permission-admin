package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfDefinition;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 流程定义 VO（不含 lockVersion 等内部字段）
 */
@Data
public class WfDefinitionVO {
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
    private String remark;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;

    public static WfDefinitionVO from(WfDefinition entity) {
        if (entity == null) {
            return null;
        }
        WfDefinitionVO vo = new WfDefinitionVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
