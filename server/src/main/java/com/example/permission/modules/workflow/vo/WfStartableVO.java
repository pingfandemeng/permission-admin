package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfDefinition;
import lombok.Data;

/**
 * 可发起流程 VO（工作台发起页使用，不含流程配置）
 */
@Data
public class WfStartableVO {
    private Long id;
    private String processName;
    private String processKey;
    private String description;
    private String icon;
    private String color;
    private String businessType;
    private Integer formType;
    private Integer sort;

    public static WfStartableVO from(WfDefinition entity) {
        if (entity == null) {
            return null;
        }
        WfStartableVO vo = new WfStartableVO();
        vo.setId(entity.getId());
        vo.setProcessName(entity.getProcessName());
        vo.setProcessKey(entity.getProcessKey());
        vo.setDescription(entity.getDescription());
        vo.setIcon(entity.getIcon());
        vo.setColor(entity.getColor());
        vo.setBusinessType(entity.getBusinessType());
        vo.setFormType(entity.getFormType());
        vo.setSort(entity.getSort());
        return vo;
    }
}
