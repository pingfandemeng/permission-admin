package com.example.permission.modules.workflow.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wf_role_grant")
public class WfRoleGrant {
    @TableId(value = "id", type = IdType.AUTO)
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
    @Version
    private Integer lockVersion;
    @TableField(fill = FieldFill.INSERT)
    private String createBy;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updateBy;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
