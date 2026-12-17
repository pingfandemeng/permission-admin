package com.example.permission.modules.system.log.aspect;

import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.entity.SysOperLog;
import com.example.permission.modules.system.log.service.OperLogService;
import com.example.permission.security.ClientInfoHelper;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 操作日志切面：拦截 @OperLog 方法，记录入参（脱敏）、结果、耗时、IP，异步落库。
 * 日志写入失败不影响业务返回。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperLogAspect {

    private static final Pattern SENSITIVE_KEY = Pattern.compile("password|pwd|secret|token", Pattern.CASE_INSENSITIVE);
    private static final int MAX_LENGTH = 2000;

    private final OperLogService operLogService;
    private final ObjectMapper objectMapper;

    @Around("@annotation(operLog)")
    public Object around(ProceedingJoinPoint joinPoint, OperLog operLog) throws Throwable {
        long start = System.currentTimeMillis();
        SysOperLog record = new SysOperLog();
        fillBasic(record, joinPoint, operLog);
        try {
            Object result = joinPoint.proceed();
            record.setStatus(0);
            record.setJsonResult(truncate(toJson(result)));
            return result;
        } catch (Throwable e) {
            record.setStatus(1);
            record.setErrorMsg(truncate(e.getMessage()));
            throw e;
        } finally {
            record.setCostTime(System.currentTimeMillis() - start);
            record.setOperTime(LocalDateTime.now());
            try {
                operLogService.saveAsync(record);
            } catch (Exception ex) {
                log.warn("操作日志落库失败: {}", ex.getMessage());
            }
        }
    }

    private void fillBasic(SysOperLog record, ProceedingJoinPoint joinPoint, OperLog operLog) {
        record.setTitle(operLog.title());
        record.setBusinessType(operLog.businessType());
        record.setMethod(joinPoint.getSignature().getDeclaringTypeName() + "." + joinPoint.getSignature().getName());
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser != null) {
            record.setOperId(loginUser.getUserId());
            record.setOperName(loginUser.getUsername());
        }
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            HttpServletRequest request = attributes.getRequest();
            record.setRequestMethod(request.getMethod());
            record.setRequestUrl(request.getRequestURI());
            record.setOperIp(ClientInfoHelper.getClientIp(request));
        }
        record.setOperParam(truncate(toParamJson(joinPoint.getArgs())));
    }

    /**
     * 参数序列化：跳过不可序列化对象，密码类字段打码
     */
    private String toParamJson(Object[] args) {
        try {
            List<Object> list = new ArrayList<>();
            for (Object arg : args) {
                if (arg == null || arg instanceof HttpServletRequest || arg instanceof HttpServletResponse
                        || arg instanceof MultipartFile || arg instanceof MultipartFile[]) {
                    continue;
                }
                list.add(sanitize(arg));
            }
            return objectMapper.writeValueAsString(list);
        } catch (Exception e) {
            return "[参数序列化失败]";
        }
    }

    /**
     * 递归脱敏：顶层只打码自己的字段，嵌套对象/数组里的 password 同样要打码（如 {"user":{"password":"x"}}）
     */
    @SuppressWarnings("unchecked")
    private Object sanitize(Object obj) {
        try {
            Map<String, Object> map = objectMapper.convertValue(obj, LinkedHashMap.class);
            return sanitizeMap(map);
        } catch (Exception e) {
            return String.valueOf(obj);
        }
    }

    @SuppressWarnings("unchecked")
    private Object sanitizeMap(Map<String, Object> map) {
        Map<String, Object> safe = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            if (SENSITIVE_KEY.matcher(entry.getKey()).find()) {
                safe.put(entry.getKey(), "******");
                continue;
            }
            Object v = entry.getValue();
            if (v instanceof Map) {
                safe.put(entry.getKey(), sanitizeMap((Map<String, Object>) v));
            } else if (v instanceof Collection) {
                safe.put(entry.getKey(), sanitizeCollection((Collection<?>) v));
            } else {
                safe.put(entry.getKey(), v);
            }
        }
        return safe;
    }

    private Object sanitizeCollection(Collection<?> collection) {
        List<Object> list = new ArrayList<>(collection.size());
        for (Object item : collection) {
            if (item instanceof Map) {
                list.add(sanitizeMap((Map<String, Object>) item));
            } else if (item instanceof Collection) {
                list.add(sanitizeCollection((Collection<?>) item));
            } else {
                list.add(item);
            }
        }
        return list;
    }

    private String toJson(Object obj) {
        if (obj == null) {
            return "";
        }
        if (obj instanceof R) {
            R<?> r = (R<?>) obj;
            try {
                return objectMapper.writeValueAsString(r);
            } catch (Exception e) {
                return "";
            }
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "";
        }
    }

    private String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() > MAX_LENGTH ? s.substring(0, MAX_LENGTH) : s;
    }
}
