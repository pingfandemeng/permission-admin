package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfIncident;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 流程异常 VO（不含 lockVersion 等内部字段）
 */
@Data
public class WfIncidentVO {
    private Long id;
    private Long instanceId;
    private Long taskId;
    private Long eventId;
    private String incidentType;
    private String title;
    private String detail;
    private String nodeId;
    private Integer status;
    private Long ownerId;
    private String ownerName;
    private String handleNote;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public static WfIncidentVO from(WfIncident entity) {
        if (entity == null) {
            return null;
        }
        WfIncidentVO vo = new WfIncidentVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
