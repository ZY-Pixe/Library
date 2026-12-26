package com.lib.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记接口需要的权限码（RBAC）。
 *
 * <p>可标注在类或方法上，方法上的标注优先。拦截器在 {@link RequireLogin}
 * 之外再做一次权限码校验，未命中返回 403。
 * 权限码取自 permission 表，常量见 com.lib.common.PermissionCodes。</p>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    /** 权限码，如 building:add */
    String value();
}
