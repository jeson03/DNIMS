package com.dnims.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 服务端角色校验注解。
 * 标注在 Controller 类或方法上，由 AuthInterceptor 在进入 Controller 之前检查当前登录用户的角色。
 * 未标注的方法只需登录即可访问；标注后只有列出的角色可以访问，否则返回 403。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRole {

    /** 允许访问的角色列表，取值来自 {@link Roles}。 */
    String[] value();
}
