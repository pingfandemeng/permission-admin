package com.example.permission.modules.system.user.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.Size;

/**
 * 用户分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserQuery extends PageQuery {

    /** 用户名（模糊） */
    @Size(max = 32, message = "用户名不能超过 32 个字符")
    private String username;

    /** 昵称（模糊） */
    @Size(max = 32, message = "昵称不能超过 32 个字符")
    private String nickname;

    /** 状态：0 正常，1 停用 */
    private Integer status;
}
