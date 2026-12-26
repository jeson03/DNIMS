package com.dnims.model;

import java.math.BigDecimal;

/**
 * 入库明细实体（含关联商品展示字段），对应表 inbound_order_detail。
 */
public class InboundDetail {

    private Long inboundDetailId;
    private Long inboundId;
    private Long productId;
    private BigDecimal inboundQuantity;
    private BigDecimal unitPrice;

    // 关联 product / product_category 得到的展示字段
    private String productCode;
    private String productName;
    private String specification;
    private String unit;
    private String categoryName;

    public Long getInboundDetailId() {
        return inboundDetailId;
    }

    public void setInboundDetailId(Long inboundDetailId) {
        this.inboundDetailId = inboundDetailId;
    }

    public Long getInboundId() {
        return inboundId;
    }

    public void setInboundId(Long inboundId) {
        this.inboundId = inboundId;
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public BigDecimal getInboundQuantity() {
        return inboundQuantity;
    }

    public void setInboundQuantity(BigDecimal inboundQuantity) {
        this.inboundQuantity = inboundQuantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public String getProductCode() {
        return productCode;
    }

    public void setProductCode(String productCode) {
        this.productCode = productCode;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public String getSpecification() {
        return specification;
    }

    public void setSpecification(String specification) {
        this.specification = specification;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }
}
