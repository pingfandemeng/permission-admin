package com.example.permission.modules.system.config.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 参数配置查询
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ConfigQuery extends PageQuery {

    /** 参数名称（模糊） */
    private String configName;

    /** 参数键名（模糊） */
    private String configKey;
}
