package com.example.permission.common.core;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

/**
 * 分页查询基类：pageNum 从 1 开始，pageSize 上限 100 防止一次拉爆
 */
@Data
public class PageQuery {

    @Min(value = 1, message = "pageNum 必须大于 0")
    private Integer pageNum = 1;

    @Min(value = 1, message = "pageSize 必须大于 0")
    @Max(value = 100, message = "pageSize 不能超过 100")
    private Integer pageSize = 10;

    public long offset() {
        return (long) (pageNum - 1) * pageSize;
    }
}
