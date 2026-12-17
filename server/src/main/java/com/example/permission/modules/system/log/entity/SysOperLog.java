package com.example.permission.modules.system.log.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 操作日志表 sys_oper_log
 */
@Data
@TableName("sys_oper_log")
public class SysOperLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 模块标题 */
    private String title;

    /** 业务类型：0 其他，1 新增，2 修改，3 删除，4 授权，5 清空 */
    private Integer businessType;

    /** 方法全名 */
    private String method;

    /** HTTP 方法 */
    private String requestMethod;

    /** 请求地址 */
    private String requestUrl;

    /** 操作人ID */
    private Long operId;

    /** 操作人账号 */
    private String operName;

    /** 操作IP */
    private String operIp;

    /** 请求参数（已脱敏） */
    private String operParam;

    /** 返回结果（截断） */
    private String jsonResult;

    /** 状态：0 成功，1 失败 */
    private Integer status;

    /** 错误信息 */
    private String errorMsg;

    /** 操作时间 */
    private LocalDateTime operTime;

    /** 耗时（毫秒） */
    private Long costTime;
}
