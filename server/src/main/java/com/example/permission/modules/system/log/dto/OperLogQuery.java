package com.example.permission.modules.system.log.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.Size;

/**
 * 操作日志查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OperLogQuery extends PageQuery {

    /** 模块标题 */
    @Size(max = 64, message = "模块标题不能超过 64 个字符")
    private String title;

    /** 操作人账号 */
    @Size(max = 32, message = "操作人账号不能超过 32 个字符")
    private String operName;

    /** 业务类型 */
    private Integer businessType;

    /** 状态：0 成功，1 失败 */
    private Integer status;

    /** 开始时间：yyyy-MM-dd */
    @Size(max = 32, message = "开始时间不能超过 32 个字符")
    private String beginTime;

    /** 结束时间：yyyy-MM-dd */
    @Size(max = 32, message = "结束时间不能超过 32 个字符")
    private String endTime;
}
