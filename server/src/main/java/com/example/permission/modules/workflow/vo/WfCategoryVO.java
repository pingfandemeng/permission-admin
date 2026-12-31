package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfCategory;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 流程分类 VO
 */
@Data
public class WfCategoryVO {
    private Long id;
    private Long parentId;
    private String categoryName;
    private String categoryCode;
    private String icon;
    private String color;
    private Integer sort;
    private Integer status;
    private String description;
    private String remark;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;

    public static WfCategoryVO from(WfCategory entity) {
        if (entity == null) {
            return null;
        }
        WfCategoryVO vo = new WfCategoryVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
