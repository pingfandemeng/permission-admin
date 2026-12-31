package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfCc;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 抄送记录 VO
 */
@Data
public class WfCcVO {
    private Long id;
    private Long instanceId;
    private String nodeId;
    private String nodeName;
    private String nodeRunId;
    private Long ccUserId;
    private String ccUserName;
    private Long senderId;
    private String senderName;
    private Integer ccType;
    private String ccReason;
    private Integer isRead;
    private LocalDateTime readTime;
    private LocalDateTime ccTime;
    private LocalDateTime createTime;
    private String title;
    private String instanceNo;
    private String starterName;
    private Integer instanceStatus;

    public static WfCcVO from(WfCc entity) {
        if (entity == null) {
            return null;
        }
        WfCcVO vo = new WfCcVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
