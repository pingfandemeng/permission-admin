package com.example.permission.modules.system.dict.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.Size;

@Data
@EqualsAndHashCode(callSuper = true)
public class DictTypeQuery extends PageQuery {

    /** 字典名称（模糊） */
    @Size(max = 64, message = "字典名称不能超过 64 个字符")
    private String dictName;

    /** 字典类型编码（模糊） */
    @Size(max = 64, message = "字典类型编码不能超过 64 个字符")
    private String dictType;

    private Integer status;
}
