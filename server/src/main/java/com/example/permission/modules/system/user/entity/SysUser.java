package com.example.permission.modules.system.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.permission.common.core.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户表 sys_user
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 登录名（全局唯一） */
    private String username;

    /** 密码（BCrypt 哈希） */
    private String password;

    /** 密码最后修改时间 */
    private LocalDateTime pwdUpdateTime;

    /** 首次登录需强制改密：0 否，1 是 */
    private Integer needChangePwd;

    /** 昵称 */
    private String nickname;

    /** 邮箱 */
    private String email;

    /** 手机号 */
    private String phone;

    /** 头像 */
    private String avatar;

    /** 状态：0 正常，1 停用 */
    private Integer status;

    /** 备注 */
    private String remark;
}
