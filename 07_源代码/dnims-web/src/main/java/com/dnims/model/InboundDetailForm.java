package com.dnims.model;

import java.math.BigDecimal;

/**
 * 入库单表单中的一条明细输入。
 * 页面字段：details[i].productId / details[i].quantity / details[i].unitPrice。
 */
public class InboundDetailForm {

    private Long productId;
    private BigDecimal quantity;
    /** 入库时参考单价，可为空（对应数据库 unit_price NULL）。 */
    private BigDecimal unitPrice;

    public InboundDetailForm() {
    }

    public InboundDetailForm(Long productId, BigDecimal quantity, BigDecimal unitPrice) {
        this.productId = productId;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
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

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }
}
