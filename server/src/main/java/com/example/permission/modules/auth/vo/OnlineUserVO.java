package com.example.permission.modules.auth.vo;

import lombok.Data;

/**
 * 在线用户会话视图
 */
@Data
public class OnlineUserVO {

    /** JWT 唯一ID，也用于强制下线 */
    private String tokenId;

    private Long userId;

    private String username;

    private String nickname;

    /** 登录时间（yyyy-MM-dd HH:mm:ss） */
    private String loginTime;

    /** 会话剩余有效期（秒） */
    private Long remainSeconds;

    /** 是否当前请求所在的会话 */
    private Boolean current;
}
