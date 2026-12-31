package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfMessage;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 站内消息 VO（不含渠道/重试/dedupKey 等内部字段）
 */
@Data
public class WfMessageVO {
    private Long id;
    private String messageNo;
    private Long instanceId;
    private Long taskId;
    private Long ccId;
    private Integer messageType;
    private String title;
    private String content;
    private Long senderId;
    private String senderName;
    private Long receiverId;
    private String receiverName;
    private Integer isRead;
    private LocalDateTime sendTime;
    private LocalDateTime readTime;
    private LocalDateTime createTime;

    public static WfMessageVO from(WfMessage entity) {
        if (entity == null) {
            return null;
        }
        WfMessageVO vo = new WfMessageVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
