package com.example.permission.modules.workflow.vo;

import com.example.permission.modules.workflow.entity.WfRoleGrant;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;

/**
 * 角色授权记录 VO（不含 lockVersion 等内部字段）
 */
@Data
public class WfRoleGrantVO {
    private Long id;
    private Long instanceId;
    private Long userId;
    private String userName;
    private Long roleId;
    private String roleName;
    private Integer grantType;
    private String grantReason;
    private Integer alreadyOwned;
    private LocalDateTime startTime;
    private LocalDateTime expireTime;
    private LocalDateTime grantTime;
    private Integer status;
    private LocalDateTime revokeTime;
    private String revokeReason;
    private Long revokeUserId;
    private String createBy;
    private LocalDateTime createTime;
    private String updateBy;
    private LocalDateTime updateTime;

    public static WfRoleGrantVO from(WfRoleGrant entity) {
        if (entity == null) {
            return null;
        }
        WfRoleGrantVO vo = new WfRoleGrantVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
