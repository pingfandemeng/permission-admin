package com.example.permission.modules.system.log.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.Size;

/**
 * 登录日志查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LoginLogQuery extends PageQuery {

    /** 登录账号 */
    @Size(max = 32, message = "登录账号不能超过 32 个字符")
    private String username;

    /** 状态：0 成功，1 失败 */
    private Integer status;

    /** 登录IP */
    @Size(max = 64, message = "登录IP不能超过 64 个字符")
    private String ipaddr;

    /** 开始时间 */
    @Size(max = 32, message = "开始时间不能超过 32 个字符")
    private String beginTime;

    /** 结束时间 */
    @Size(max = 32, message = "结束时间不能超过 32 个字符")
    private String endTime;
}
