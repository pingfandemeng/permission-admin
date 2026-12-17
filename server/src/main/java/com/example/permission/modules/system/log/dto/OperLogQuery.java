package com.example.permission.modules.system.log.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 操作日志查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OperLogQuery extends PageQuery {

    /** 模块标题 */
    private String title;

    /** 操作人账号 */
    private String operName;

    /** 业务类型 */
    private Integer businessType;

    /** 状态：0 成功，1 失败 */
    private Integer status;

    /** 开始时间：yyyy-MM-dd */
    private String beginTime;

    /** 结束时间：yyyy-MM-dd */
    private String endTime;
}
