package com.example.permission.common.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 逗号分隔 ID 字符串解析工具
 */
public final class IdUtils {

    private IdUtils() {
    }

    public static List<Long> parseIds(String ids) {
        List<Long> list = new ArrayList<>();
        if (ids == null || ids.trim().isEmpty()) {
            return list;
        }
        Arrays.stream(ids.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(s -> {
            try {
                list.add(Long.valueOf(s));
            } catch (NumberFormatException ignored) {
            }
        });
        return list;
    }
}
