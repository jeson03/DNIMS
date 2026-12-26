package com.dnims.model;

import java.math.BigDecimal;

/**
 * 出库单表单中的一条明细输入。
 * 页面字段：details[i].productId / details[i].quantity。
 */
public class OutboundDetailForm {

    private Long productId;
    private BigDecimal quantity;

    public OutboundDetailForm() {
    }

    public OutboundDetailForm(Long productId, BigDecimal quantity) {
        this.productId = productId;
        this.quantity = quantity;
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }
}
