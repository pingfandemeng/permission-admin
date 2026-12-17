package com.example.permission.modules.system.dict.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DictDataQuery extends PageQuery {

    /** 字典类型编码（精确） */
    private String dictType;

    /** 显示标签（模糊） */
    private String dictLabel;

    private Integer status;
}
