package com.example.permission.security;

import com.example.permission.modules.system.log.entity.SysLoginLog;
import com.example.permission.modules.system.log.mapper.LoginLogMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * 客户端信息解析 + 登录日志异步落库
 */
@Component
public class ClientInfoHelper {

    @Resource
    private LoginLogMapper loginLogMapper;

    /** 登录日志异步落库线程池（避免登录主链路多一次同步 DB 写） */
    @Resource(name = "logExecutor")
    private Executor logExecutor;

    @Value("${captcha.expire-seconds:120}")
    private long captchaExpireSeconds;

    /** 可信代理列表：只有来自这些地址的请求才采信 X-Forwarded-For / X-Real-IP */
    private static volatile String TRUSTED_PROXIES = "127.0.0.1,::1,0:0:0:0:0:0:0:1";

    @Value("${security.trusted-proxies:127.0.0.1,::1,0:0:0:0:0:0:0:1}")
    public void setTrustedProxies(String trustedProxies) {
        TRUSTED_PROXIES = trustedProxies == null ? "" : trustedProxies;
    }

    public long getCaptchaExpireSeconds() {
        return captchaExpireSeconds;
    }

    /**
     * 取客户端 IP：仅当请求来自可信代理时，才采信 X-Forwarded-For / X-Real-IP。
     * XFF 取最后一段：Nginx 的 proxy_add_x_forwarded_for 会把真实客户端地址追加在末尾，
     * 而第一段可由客户端自行伪造（会绕过按 IP 的限流）。
     */
    public static String getClientIp(javax.servlet.http.HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String remote = request.getRemoteAddr();
        if (!isTrustedProxy(remote)) {
            return notBlank(remote) ? remote : "unknown";
        }
        String xff = request.getHeader("X-Forwarded-For");
        if (notBlank(xff)) {
            String[] parts = xff.split(",");
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = parts[i].trim();
                if (notBlank(candidate) && !"unknown".equalsIgnoreCase(candidate)) {
                    return candidate;
                }
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (notBlank(realIp) && !"unknown".equalsIgnoreCase(realIp.trim())) {
            return realIp.trim();
        }
        return notBlank(remote) ? remote : "unknown";
    }

    private static boolean isTrustedProxy(String remote) {
        if (!notBlank(remote)) {
            return false;
        }
        for (String item : TRUSTED_PROXIES.split(",")) {
            if (remote.equals(item.trim())) {
                return true;
            }
        }
        return false;
    }

    public static String getBrowser(String userAgent) {
        if (userAgent == null) {
            return "Unknown";
        }
        String ua = userAgent.toLowerCase();
        if (ua.contains("edg/")) {
            return "Edge";
        }
        if (ua.contains("chrome/")) {
            return "Chrome";
        }
        if (ua.contains("firefox/")) {
            return "Firefox";
        }
        if (ua.contains("safari/")) {
            return "Safari";
        }
        if (ua.contains("curl/")) {
            return "curl";
        }
        return "Unknown";
    }

    public static String getOs(String userAgent) {
        if (userAgent == null) {
            return "Unknown";
        }
        String ua = userAgent.toLowerCase();
        if (ua.contains("windows")) {
            return "Windows";
        }
        if (ua.contains("mac os") || ua.contains("macintosh")) {
            return "macOS";
        }
        if (ua.contains("android")) {
            return "Android";
        }
        if (ua.contains("iphone") || ua.contains("ipad")) {
            return "iOS";
        }
        if (ua.contains("linux")) {
            return "Linux";
        }
        return "Unknown";
    }

    /**
     * 写入登录日志（失败不影响登录主流程）
     */
    /**
     * 登录日志落库：异步执行，不占用登录请求线程（写失败只记警告，不影响登录结果）
     */
    public void saveLoginLog(String username, String ip, String userAgent, int status, String msg) {
        try {
            final SysLoginLog log = new SysLoginLog();
            log.setUsername(username);
            log.setIpaddr(ip);
            log.setLoginLocation(getLocation(ip));
            log.setBrowser(getBrowser(userAgent));
            log.setOs(getOs(userAgent));
            log.setStatus(status);
            log.setMsg(msg);
            log.setLoginTime(LocalDateTime.now());
            logExecutor.execute(() -> {
                try {
                    loginLogMapper.insert(log);
                } catch (Exception e) {
                    org.slf4j.LoggerFactory.getLogger(ClientInfoHelper.class)
                            .warn("保存登录日志失败: {}", e.getMessage());
                }
            });
        } catch (Exception e) {
            // 线程池拒绝等异常也不能影响登录
            org.slf4j.LoggerFactory.getLogger(ClientInfoHelper.class).warn("登录日志提交失败: {}", e.getMessage());
        }
    }

    /** 简单内网/本机判断，外网 IP 暂不解析，返回「未知」 */
    public static String getLocation(String ip) {
        if (ip == null) {
            return "未知";
        }
        if ("127.0.0.1".equals(ip) || "::1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip)) {
            return "内网IP";
        }
        if (ip.startsWith("10.") || ip.startsWith("192.168.") || ip.startsWith("172.")) {
            return "内网IP";
        }
        return "未知";
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }

    public static List<String> split(String s) {
        return Arrays.asList(s.split(","));
    }
}
