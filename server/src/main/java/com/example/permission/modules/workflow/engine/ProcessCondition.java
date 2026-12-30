package com.example.permission.modules.workflow.engine;

import lombok.Data;

/**
 * 单个条件
 */
@Data
public class ProcessCondition {

    private String field;
    /** eq / ne / gt / gte / lt / lte / contains */
    private String op;
    private Object value;
}
