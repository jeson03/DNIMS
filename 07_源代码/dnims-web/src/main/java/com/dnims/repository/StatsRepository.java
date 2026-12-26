package com.dnims.repository;

import com.dnims.model.CategoryStatRow;
import com.dnims.model.ProductStatRow;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * M5 统计分析查询。
 * 入库、出库分别使用独立子查询按商品/分类汇总后再关联，避免把入库明细和出库明细直接连接造成行数放大。
 */
@Repository
public class StatsRepository {

    public record InboundTotals(long orderCount, BigDecimal totalQty, BigDecimal totalAmount) {
    }

    public record OutboundTotals(long orderCount, BigDecimal totalQty) {
    }

    public record ProductCounts(long total, long active) {
    }

    private final JdbcTemplate jdbcTemplate;

    public StatsRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public InboundTotals inboundTotals(LocalDateTime from, LocalDateTime to) {
        String sql = "SELECT COUNT(DISTINCT o.inbound_id) AS order_count, "
                + "COALESCE(SUM(d.inbound_quantity), 0) AS total_qty, "
                + "COALESCE(SUM(d.inbound_quantity * COALESCE(d.unit_price, p.unit_price)), 0) AS total_amount "
                + "FROM inbound_order o "
                + "JOIN inbound_order_detail d ON d.inbound_id = o.inbound_id "
                + "JOIN product p ON p.product_id = d.product_id "
                + "WHERE o.inbound_time >= ? AND o.inbound_time < ?";
        return jdbcTemplate.queryForObject(sql, (rs, rowNum) -> new InboundTotals(
                rs.getLong("order_count"),
                rs.getBigDecimal("total_qty"),
                rs.getBigDecimal("total_amount")), from, to);
    }

    public OutboundTotals outboundTotals(LocalDateTime from, LocalDateTime to) {
        String sql = "SELECT COUNT(DISTINCT o.outbound_id) AS order_count, "
                + "COALESCE(SUM(d.outbound_quantity), 0) AS total_qty "
                + "FROM outbound_order o "
                + "JOIN outbound_order_detail d ON d.outbound_id = o.outbound_id "
                + "WHERE o.outbound_time >= ? AND o.outbound_time < ?";
        return jdbcTemplate.queryForObject(sql, (rs, rowNum) -> new OutboundTotals(
                rs.getLong("order_count"),
                rs.getBigDecimal("total_qty")), from, to);
    }

    public ProductCounts productCounts() {
        String sql = "SELECT COUNT(*) AS total, "
                + "COALESCE(SUM(CASE WHEN product_status = 1 THEN 1 ELSE 0 END), 0) AS active "
                + "FROM product";
        return jdbcTemplate.queryForObject(sql, (rs, rowNum) -> new ProductCounts(
                rs.getLong("total"), rs.getLong("active")));
    }

    public long lowStockCount() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product WHERE product_status = 1 AND stock_quantity <= safety_stock", Long.class);
        return count == null ? 0L : count;
    }

    /**
     * 按商品汇总统计期间内的入库量、参考金额、出库量，同时带出当前库存。
     * 入库和出库各自在子查询中按 product_id 聚合，外层每个商品只有一行。
     */
    public List<ProductStatRow> productStats(LocalDateTime from, LocalDateTime to) {
        String sql = "SELECT p.product_id, p.product_code, p.product_name, p.unit, c.category_name, "
                + "p.stock_quantity, p.safety_stock, p.product_status, "
                + "COALESCE(i.qty, 0) AS inbound_qty, COALESCE(i.amount, 0) AS inbound_amount, "
                + "COALESCE(o.qty, 0) AS outbound_qty "
                + "FROM product p "
                + "JOIN product_category c ON p.category_id = c.category_id "
                + "LEFT JOIN ( "
                + "  SELECT d.product_id, SUM(d.inbound_quantity) AS qty, "
                + "         SUM(d.inbound_quantity * COALESCE(d.unit_price, p2.unit_price)) AS amount "
                + "  FROM inbound_order_detail d "
                + "  JOIN inbound_order io ON d.inbound_id = io.inbound_id "
                + "  JOIN product p2 ON p2.product_id = d.product_id "
                + "  WHERE io.inbound_time >= ? AND io.inbound_time < ? "
                + "  GROUP BY d.product_id "
                + ") i ON i.product_id = p.product_id "
                + "LEFT JOIN ( "
                + "  SELECT d.product_id, SUM(d.outbound_quantity) AS qty "
                + "  FROM outbound_order_detail d "
                + "  JOIN outbound_order oo ON d.outbound_id = oo.outbound_id "
                + "  WHERE oo.outbound_time >= ? AND oo.outbound_time < ? "
                + "  GROUP BY d.product_id "
                + ") o ON o.product_id = p.product_id "
                + "ORDER BY inbound_qty DESC, outbound_qty DESC, p.product_code ASC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            ProductStatRow row = new ProductStatRow();
            row.setProductId(rs.getLong("product_id"));
            row.setProductCode(rs.getString("product_code"));
            row.setProductName(rs.getString("product_name"));
            row.setUnit(rs.getString("unit"));
            row.setCategoryName(rs.getString("category_name"));
            row.setStockQuantity(rs.getBigDecimal("stock_quantity"));
            row.setSafetyStock(rs.getBigDecimal("safety_stock"));
            row.setProductStatus(rs.getInt("product_status"));
            row.setInboundQty(rs.getBigDecimal("inbound_qty"));
            row.setInboundAmount(rs.getBigDecimal("inbound_amount"));
            row.setOutboundQty(rs.getBigDecimal("outbound_qty"));
            return row;
        }, from, to, from, to);
    }

    /**
     * 按商品分类汇总统计期间内的入库量、出库量。
     * 入库、出库各自按 category_id 聚合后关联分类表，每个分类一行。
     */
    public List<CategoryStatRow> categoryStats(LocalDateTime from, LocalDateTime to) {
        String sql = "SELECT c.category_name, COALESCE(inb.qty, 0) AS inbound_qty, COALESCE(outb.qty, 0) AS outbound_qty "
                + "FROM product_category c "
                + "LEFT JOIN ( "
                + "  SELECT p.category_id, SUM(d.inbound_quantity) AS qty "
                + "  FROM inbound_order_detail d "
                + "  JOIN inbound_order io ON d.inbound_id = io.inbound_id "
                + "  JOIN product p ON p.product_id = d.product_id "
                + "  WHERE io.inbound_time >= ? AND io.inbound_time < ? "
                + "  GROUP BY p.category_id "
                + ") inb ON inb.category_id = c.category_id "
                + "LEFT JOIN ( "
                + "  SELECT p.category_id, SUM(d.outbound_quantity) AS qty "
                + "  FROM outbound_order_detail d "
                + "  JOIN outbound_order oo ON d.outbound_id = oo.outbound_id "
                + "  JOIN product p ON p.product_id = d.product_id "
                + "  WHERE oo.outbound_time >= ? AND oo.outbound_time < ? "
                + "  GROUP BY p.category_id "
                + ") outb ON outb.category_id = c.category_id "
                + "ORDER BY c.category_id";
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            CategoryStatRow row = new CategoryStatRow();
            row.setCategoryName(rs.getString("category_name"));
            row.setInboundQty(rs.getBigDecimal("inbound_qty"));
            row.setOutboundQty(rs.getBigDecimal("outbound_qty"));
            return row;
        }, from, to, from, to);
    }
}
