package com.example.permission.modules.workflow.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class WfPageQuery extends PageQuery {
    private String keyword;
    private Integer status;
    private Long categoryId;
    private String processKey;
}
