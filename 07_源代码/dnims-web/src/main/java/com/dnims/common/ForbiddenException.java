package com.dnims.common;

/**
 * 当前登录用户角色不具备访问权限时抛出，由全局异常处理转换为 403 页面。
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
