package com.example.permission.modules.system.log.aspect;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解：标注在 Controller 方法上，由 OperLogAspect 切面处理
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperLog {

    /** 模块标题，如「用户管理」 */
    String title() default "";

    /** 业务类型：0 其他，1 新增，2 修改，3 删除，4 授权，5 清空 */
    int businessType() default 0;
}
