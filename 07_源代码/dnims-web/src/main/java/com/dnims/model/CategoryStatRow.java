package com.dnims.model;

import java.math.BigDecimal;

/**
 * 按商品分类汇总的出入库统计行（M5）。
 */
public class CategoryStatRow {

    private String categoryName;
    private BigDecimal inboundQty;
    private BigDecimal outboundQty;

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public BigDecimal getInboundQty() {
        return inboundQty;
    }

    public void setInboundQty(BigDecimal inboundQty) {
        this.inboundQty = inboundQty;
    }

    public BigDecimal getOutboundQty() {
        return outboundQty;
    }

    public void setOutboundQty(BigDecimal outboundQty) {
        this.outboundQty = outboundQty;
    }

    /** 分类净变化量 = 分类入库合计 - 分类出库合计。 */
    public BigDecimal getNetQty() {
        return inboundQty.subtract(outboundQty);
    }
}
