package com.example.permission.common.core;

import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 分页返回结构：{ total, rows }
 */
@Data
public class PageResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private long total;
    private List<T> rows;

    public static <T> PageResult<T> of(IPage<T> page) {
        PageResult<T> result = new PageResult<>();
        result.setTotal(page.getTotal());
        result.setRows(page.getRecords());
        return result;
    }

    public static <T> PageResult<T> of(List<T> rows, long total) {
        PageResult<T> result = new PageResult<>();
        result.setTotal(total);
        result.setRows(rows);
        return result;
    }
}
