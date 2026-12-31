package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 流程定义版本 VO
 */
@Data
public class WfDefinitionVersionVO {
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

    public static WfDefinitionVersionVO from(WfDefinitionVersion entity) {
        if (entity == null) {
            return null;
        }
        WfDefinitionVersionVO vo = new WfDefinitionVersionVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
