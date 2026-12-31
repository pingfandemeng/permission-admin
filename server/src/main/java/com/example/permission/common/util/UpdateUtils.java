package com.example.permission.common.util;

import com.example.permission.common.exception.ServiceException;

/**
 * 条件更新/乐观锁更新结果校验工具
 */
public final class UpdateUtils {

    private UpdateUtils() {
    }

    /** 关键更新必须命中记录，否则说明数据已被并发修改 */
    public static void requireUpdated(int updated) {
        if (updated <= 0) {
            throw new ServiceException("数据已被修改，请刷新后重试");
        }
    }
}
