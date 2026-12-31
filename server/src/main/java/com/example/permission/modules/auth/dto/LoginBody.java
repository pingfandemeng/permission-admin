package com.example.permission.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
@Schema(description = "登录请求")
public class LoginBody {

    @NotBlank(message = "用户名不能为空")
    @Size(max = 32, message = "用户名不能超过 32 个字符")
    @Schema(description = "用户名", example = "admin")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 5, max = 64, message = "密码长度需在 5~64 位之间")
    @Schema(description = "密码", example = "Admin@123")
    private String password;

    @Size(max = 32, message = "验证码不能超过 32 个字符")
    @Schema(description = "验证码（开启验证码时必填）", example = "8x3k")
    private String code;

    @Size(max = 64, message = "验证码标识不能超过 64 个字符")
    @Schema(description = "验证码唯一标识", example = "a1b2c3d4-e5f6")
    private String uuid;
}
