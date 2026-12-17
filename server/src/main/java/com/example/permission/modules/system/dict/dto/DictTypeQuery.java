package com.example.permission.modules.system.dict.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DictTypeQuery extends PageQuery {

    /** 字典名称（模糊） */
    private String dictName;

    /** 字典类型编码（模糊） */
    private String dictType;

    private Integer status;
}
