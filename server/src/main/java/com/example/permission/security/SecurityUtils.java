package com.example.permission.security;

import com.example.permission.common.exception.ServiceException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录人工具类
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static LoginUser getLoginUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser) {
            return (LoginUser) authentication.getPrincipal();
        }
        return null;
    }

    /** 获取当前登录人，未登录抛 401 业务异常 */
    public static LoginUser requireLogin() {
        LoginUser user = getLoginUser();
        if (user == null || user.getUserId() == null) {
            throw new ServiceException(401, "未登录或登录已过期");
        }
        return user;
    }

    public static Long getUserId() {
        LoginUser user = getLoginUser();
        return user == null ? null : user.getUserId();
    }

    public static String getUsername() {
        LoginUser user = getLoginUser();
        return user == null ? null : user.getUsername();
    }

    public static String getToken() {
        LoginUser user = getLoginUser();
        return user == null ? null : user.getToken();
    }
}
