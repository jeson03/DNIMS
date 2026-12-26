package com.dnims.common;

/**
 * 业务规则校验失败异常（用户可在页面上看到提示）。
 * 继承 RuntimeException，在 @Transactional 方法中抛出会触发事务回滚。
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
