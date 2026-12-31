package com.example.permission.modules.workflow.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.Size;

@Data
@EqualsAndHashCode(callSuper = true)
public class WfPageQuery extends PageQuery {
    @Size(max = 100, message = "关键字不能超过100个字符")
    private String keyword;
    private Integer status;
    private Long categoryId;
    @Size(max = 64, message = "流程标识不能超过64个字符")
    private String processKey;
}
