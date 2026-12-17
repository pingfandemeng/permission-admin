package com.example.permission.modules.system.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * 用户修改请求（不含用户名、密码）
 */
@Data
@Schema(description = "用户修改")
public class UserUpdateDTO {

    @NotBlank(message = "昵称不能为空")
    @Size(max = 32, message = "昵称不能超过 32 个字符")
    private String nickname;

    @Email(message = "邮箱格式不正确")
    @Size(max = 64, message = "邮箱不能超过 64 个字符")
    private String email;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String remark;

    @Schema(description = "角色ID列表（可选，传了则同步更新）")
    private List<Long> roleIds;
}
