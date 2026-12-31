package com.example.permission.modules.system.dict.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.Size;

@Data
@EqualsAndHashCode(callSuper = true)
public class DictDataQuery extends PageQuery {

    /** 字典类型编码（精确） */
    @Size(max = 64, message = "字典类型编码不能超过 64 个字符")
    private String dictType;

    /** 显示标签（模糊） */
    @Size(max = 64, message = "显示标签不能超过 64 个字符")
    private String dictLabel;

    private Integer status;
}
