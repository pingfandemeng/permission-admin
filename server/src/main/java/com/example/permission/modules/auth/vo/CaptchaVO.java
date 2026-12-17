package com.example.permission.modules.auth.vo;

import lombok.Data;

/**
 * 图形验证码视图
 */
@Data
public class CaptchaVO {

    /** 是否开启验证码 */
    private boolean enabled;

    /** 验证码唯一标识（登录时一并提交） */
    private String uuid;

    /** Base64 图片 */
    private String img;
}
