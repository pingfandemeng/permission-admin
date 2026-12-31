package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfInstance;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 工作流实例 VO（不含 formData/extData/errorMsg/requestId/lockVersion 等内部字段）
 */
@Data
public class WfInstanceVO {
    private Long id;
    private String instanceNo;
    private Long definitionId;
    private Long definitionVersionId;
    private String processKey;
    private String processName;
    private Integer versionNo;
    private String title;
    private String summary;
    private String businessType;
    private String businessId;
    private String businessNo;
    private Integer formRevision;
    private Long starterId;
    private String starterName;
    private Long starterDeptId;
    private String starterDeptName;
    private String currentNodeId;
    private String currentNodeName;
    private String currentNodeRunId;
    private Integer status;
    private Integer priority;
    private Integer businessStatus;
    private Integer submitCount;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime dueTime;
    private Long duration;
    private String endReason;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;

    public static WfInstanceVO from(WfInstance entity) {
        if (entity == null) {
            return null;
        }
        WfInstanceVO vo = new WfInstanceVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
