package com.example.permission.common.util;

import com.example.permission.common.exception.ServiceException;

/**
 * 弱类型数值解析工具：用于表单/JSON 等 Object 来源字段的安全转换
 */
public final class NumberUtils {

    private NumberUtils() {
    }

    /** 宽松解析 Long：为空或格式非法返回 null */
    public static Long toLong(Object value) {
        if (value == null || "".equals(String.valueOf(value))) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    /** 宽松解析 int：为空或格式非法返回默认值 */
    public static int toInt(Object value, int defaultValue) {
        if (value == null || "".equals(String.valueOf(value))) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    /** 严格解析 Long：为空返回 null，格式非法抛业务异常 */
    public static Long requireLong(Object value, String label) {
        String text = value == null ? "" : String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(text);
        } catch (NumberFormatException e) {
            throw new ServiceException(label + "格式不正确");
        }
    }

    /** 严格解析 Integer：为空返回 null，格式非法抛业务异常 */
    public static Integer requireInt(Object value, String label) {
        String text = value == null ? "" : String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException e) {
            throw new ServiceException(label + "格式不正确");
        }
    }
}
