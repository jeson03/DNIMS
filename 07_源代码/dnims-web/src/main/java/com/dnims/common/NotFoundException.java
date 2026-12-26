package com.dnims.common;

/**
 * 查询的数据不存在时抛出，由全局异常处理转换为 404 页面。
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
