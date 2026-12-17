package com.example.permission.modules.system.log.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 登录日志表 sys_login_log（独立于操作日志）
 */
@Data
@TableName("sys_login_log")
public class SysLoginLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 登录账号 */
    private String username;

    /** 登录IP */
    private String ipaddr;

    /** 登录地点（离线库，暂存城市） */
    private String loginLocation;

    /** 浏览器 */
    private String browser;

    /** 操作系统 */
    private String os;

    /** 状态：0 成功，1 失败 */
    private Integer status;

    /** 提示消息（成功：登录成功；失败：用户名或密码错误 等） */
    private String msg;

    /** 登录时间 */
    private LocalDateTime loginTime;
}
