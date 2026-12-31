package com.example.permission.modules.system.config.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.Size;

/**
 * 参数配置查询
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ConfigQuery extends PageQuery {

    /** 参数名称（模糊） */
    @Size(max = 64, message = "参数名称不能超过 64 个字符")
    private String configName;

    /** 参数键名（模糊） */
    @Size(max = 64, message = "参数键名不能超过 64 个字符")
    private String configKey;
}
