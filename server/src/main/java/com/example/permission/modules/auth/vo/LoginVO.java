package com.example.permission.modules.auth.vo;

import lombok.Data;

/**
 * 登录响应：token 有效期（秒）
 */
@Data
public class LoginVO {

    private String token;

    private long expiresIn;

    /** 是否需要在登录后强制修改初始密码 */
    private boolean needChangePwd;

    /** 首次登录需强制改密时，提示文案 */
    private String tip;

    public LoginVO() {
    }

    public LoginVO(String token, long expiresIn) {
        this.token = token;
        this.expiresIn = expiresIn;
    }
}
