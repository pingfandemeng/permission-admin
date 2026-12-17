package com.example.permission.modules.system.log.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 登录日志查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LoginLogQuery extends PageQuery {

    /** 登录账号 */
    private String username;

    /** 状态：0 成功，1 失败 */
    private Integer status;

    /** 登录IP */
    private String ipaddr;

    /** 开始时间 */
    private String beginTime;

    /** 结束时间 */
    private String endTime;
}
