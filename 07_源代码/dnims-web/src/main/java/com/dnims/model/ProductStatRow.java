package com.dnims.model;

import java.math.BigDecimal;

/**
 * 按商品汇总的出入库统计行（M5）。
 * 入库、出库分别由子查询汇总后再关联，避免直接连接两表明细造成行数放大。
 */
public class ProductStatRow {

    private Long productId;
    private String productCode;
    private String productName;
    private String unit;
    private String categoryName;
    private Integer productStatus;
    private BigDecimal stockQuantity;
    private BigDecimal safetyStock;
    private BigDecimal inboundQty;
    private BigDecimal inboundAmount;
    private BigDecimal outboundQty;
    /** 用于页面横向条形图的宽度百分比（0-100）。 */
    private int inboundPct;
    private int outboundPct;

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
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

    public Integer getProductStatus() {
        return productStatus;
    }

    public void setProductStatus(Integer productStatus) {
        this.productStatus = productStatus;
    }

    public BigDecimal getStockQuantity() {
        return stockQuantity;
    }

    public void setStockQuantity(BigDecimal stockQuantity) {
        this.stockQuantity = stockQuantity;
    }

    public BigDecimal getSafetyStock() {
        return safetyStock;
    }

    public void setSafetyStock(BigDecimal safetyStock) {
        this.safetyStock = safetyStock;
    }

    public BigDecimal getInboundQty() {
        return inboundQty;
    }

    public void setInboundQty(BigDecimal inboundQty) {
        this.inboundQty = inboundQty;
    }

    public BigDecimal getInboundAmount() {
        return inboundAmount;
    }

    public void setInboundAmount(BigDecimal inboundAmount) {
        this.inboundAmount = inboundAmount;
    }

    public BigDecimal getOutboundQty() {
        return outboundQty;
    }

    public void setOutboundQty(BigDecimal outboundQty) {
        this.outboundQty = outboundQty;
    }

    public int getInboundPct() {
        return inboundPct;
    }

    public void setInboundPct(int inboundPct) {
        this.inboundPct = inboundPct;
    }

    public int getOutboundPct() {
        return outboundPct;
    }

    public void setOutboundPct(int outboundPct) {
        this.outboundPct = outboundPct;
    }

    public boolean isEnabled() {
        return Integer.valueOf(1).equals(productStatus);
    }

    public boolean isLowStock() {
        return isEnabled()
                && stockQuantity != null
                && safetyStock != null
                && stockQuantity.compareTo(safetyStock) <= 0;
    }

    public String getStatusLabel() {
        return isEnabled() ? "启用" : "停用";
    }
}
