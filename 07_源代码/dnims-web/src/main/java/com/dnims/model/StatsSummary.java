package com.dnims.model;

import java.math.BigDecimal;

/**
 * 统计分析汇总指标（M5）。
 */
public class StatsSummary {

    private long totalInboundOrders;
    private long totalOutboundOrders;
    private BigDecimal totalInboundQty = BigDecimal.ZERO;
    private BigDecimal totalOutboundQty = BigDecimal.ZERO;
    private BigDecimal totalInboundAmount = BigDecimal.ZERO;
    private long productTotal;
    private long productActive;
    private long lowStockCount;

    public long getTotalInboundOrders() {
        return totalInboundOrders;
    }

    public void setTotalInboundOrders(long totalInboundOrders) {
        this.totalInboundOrders = totalInboundOrders;
    }

    public long getTotalOutboundOrders() {
        return totalOutboundOrders;
    }

    public void setTotalOutboundOrders(long totalOutboundOrders) {
        this.totalOutboundOrders = totalOutboundOrders;
    }

    public BigDecimal getTotalInboundQty() {
        return totalInboundQty;
    }

    public void setTotalInboundQty(BigDecimal totalInboundQty) {
        this.totalInboundQty = totalInboundQty;
    }

    public BigDecimal getTotalOutboundQty() {
        return totalOutboundQty;
    }

    public void setTotalOutboundQty(BigDecimal totalOutboundQty) {
        this.totalOutboundQty = totalOutboundQty;
    }

    public BigDecimal getTotalInboundAmount() {
        return totalInboundAmount;
    }

    public void setTotalInboundAmount(BigDecimal totalInboundAmount) {
        this.totalInboundAmount = totalInboundAmount;
    }

    public long getProductTotal() {
        return productTotal;
    }

    public void setProductTotal(long productTotal) {
        this.productTotal = productTotal;
    }

    public long getProductActive() {
        return productActive;
    }

    public void setProductActive(long productActive) {
        this.productActive = productActive;
    }

    public long getLowStockCount() {
        return lowStockCount;
    }

    public void setLowStockCount(long lowStockCount) {
        this.lowStockCount = lowStockCount;
    }

    /** 期间净入库量 = 入库合计 - 出库合计。 */
    public BigDecimal getNetQuantity() {
        return totalInboundQty.subtract(totalOutboundQty);
    }
}
