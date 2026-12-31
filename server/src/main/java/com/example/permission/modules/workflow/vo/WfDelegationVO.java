package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfDelegation;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 流程委托 VO
 */
@Data
public class WfDelegationVO {
    private Long id;
    private Long fromUserId;
    private String fromUserName;
    private Long toUserId;
    private String toUserName;
    private String processKey;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer status;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public static WfDelegationVO from(WfDelegation entity) {
        if (entity == null) {
            return null;
        }
        WfDelegationVO vo = new WfDelegationVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
