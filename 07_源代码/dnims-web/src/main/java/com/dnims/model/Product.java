package com.dnims.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * 商品实体，对应表 product（含受控冗余字段 stock_quantity）。
 */
public class Product {

    private Long productId;
    private String productCode;
    private String productName;
    private Long categoryId;
    private String specification;
    private String unit;
    private BigDecimal unitPrice;
    private BigDecimal stockQuantity;
    private BigDecimal safetyStock;
    private Integer productStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** 关联查询得到的分类名称（非 product 表字段）。 */
    private String categoryName;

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

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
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

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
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

    public Integer getProductStatus() {
        return productStatus;
    }

    public void setProductStatus(Integer productStatus) {
        this.productStatus = productStatus;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    // ---------- 页面展示辅助属性 ----------

    public boolean isEnabled() {
        return Integer.valueOf(1).equals(productStatus);
    }

    public String getStatusLabel() {
        return isEnabled() ? "启用" : "停用";
    }

    /** 预警规则：仅启用商品参与预警，当前库存 < 安全库存（相等不算缺货）。 */
    public boolean isLowStock() {
        return isEnabled()
                && stockQuantity != null
                && safetyStock != null
                && stockQuantity.compareTo(safetyStock) < 0;
    }

    public String getStockText() {
        return stockQuantity == null ? "0.00"
                : stockQuantity.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    public String getSafetyStockText() {
        return safetyStock == null ? "0.00"
                : safetyStock.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    public String getUnitPriceText() {
        return unitPrice == null ? "0.00"
                : unitPrice.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** 距离安全库存还差多少（仅用于低库存展示；不低于0）。 */
    public String getShortageText() {
        if (stockQuantity == null || safetyStock == null) {
            return "0.00";
        }
        BigDecimal shortage = safetyStock.subtract(stockQuantity);
        if (shortage.signum() < 0) {
            shortage = BigDecimal.ZERO;
        }
        return shortage.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
