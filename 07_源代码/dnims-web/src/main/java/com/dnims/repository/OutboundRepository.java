package com.dnims.repository;

import com.dnims.model.OutboundDetail;
import com.dnims.model.OutboundOrder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 出库单 outbound_order 与出库明细 outbound_order_detail 的数据访问。
 */
@Repository
public class OutboundRepository {

    private static final String ORDER_SELECT =
            "SELECT o.outbound_id, o.outbound_no, o.outbound_time, o.outbound_user_id, o.outbound_remark, o.created_at, "
                    + "u.username AS operator_username, u.real_name AS operator_name, "
                    + "(SELECT COUNT(*) FROM outbound_order_detail d WHERE d.outbound_id = o.outbound_id) AS item_count, "
                    + "(SELECT COALESCE(SUM(d.outbound_quantity), 0) FROM outbound_order_detail d "
                    + " WHERE d.outbound_id = o.outbound_id) AS total_quantity "
                    + "FROM outbound_order o JOIN sys_user u ON o.outbound_user_id = u.user_id ";

    private static final RowMapper<OutboundOrder> ORDER_MAPPER = (rs, rowNum) -> {
        OutboundOrder o = new OutboundOrder();
        o.setOutboundId(rs.getLong("outbound_id"));
        o.setOutboundNo(rs.getString("outbound_no"));
        o.setOutboundTime(rs.getObject("outbound_time", LocalDateTime.class));
        o.setOutboundUserId(rs.getLong("outbound_user_id"));
        o.setOutboundRemark(rs.getString("outbound_remark"));
        o.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
        o.setOperatorUsername(rs.getString("operator_username"));
        o.setOperatorName(rs.getString("operator_name"));
        o.setItemCount(rs.getLong("item_count"));
        o.setTotalQuantity(rs.getBigDecimal("total_quantity"));
        return o;
    };

    private static final RowMapper<OutboundDetail> DETAIL_MAPPER = (rs, rowNum) -> {
        OutboundDetail d = new OutboundDetail();
        d.setOutboundDetailId(rs.getLong("outbound_detail_id"));
        d.setOutboundId(rs.getLong("outbound_id"));
        d.setProductId(rs.getLong("product_id"));
        d.setOutboundQuantity(rs.getBigDecimal("outbound_quantity"));
        d.setProductCode(rs.getString("product_code"));
        d.setProductName(rs.getString("product_name"));
        d.setSpecification(rs.getString("specification"));
        d.setUnit(rs.getString("unit"));
        d.setCategoryName(rs.getString("category_name"));
        return d;
    };

    private final JdbcTemplate jdbcTemplate;

    public OutboundRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 新增出库单主表，返回自增主键 outbound_id。 */
    public long insertOrder(OutboundOrder order) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO outbound_order (outbound_no, outbound_time, outbound_user_id, outbound_remark) "
                            + "VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, order.getOutboundNo());
            ps.setObject(2, order.getOutboundTime());
            ps.setLong(3, order.getOutboundUserId());
            ps.setString(4, order.getOutboundRemark());
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("新增出库单后未取得主键");
        }
        return key.longValue();
    }

    public int insertDetail(OutboundDetail detail) {
        return jdbcTemplate.update(
                "INSERT INTO outbound_order_detail (outbound_id, product_id, outbound_quantity) VALUES (?, ?, ?)",
                detail.getOutboundId(), detail.getProductId(), detail.getOutboundQuantity());
    }

    public String findMaxNoByPrefix(String prefix) {
        List<String> list = jdbcTemplate.queryForList(
                "SELECT outbound_no FROM outbound_order WHERE outbound_no LIKE ? "
                        + "ORDER BY LENGTH(outbound_no) DESC, outbound_no DESC LIMIT 1",
                String.class, prefix + "%");
        return list.isEmpty() ? null : list.get(0);
    }

    public List<OutboundOrder> search(String noKeyword, LocalDateTime from, LocalDateTime to) {
        StringBuilder sql = new StringBuilder(ORDER_SELECT).append("WHERE 1 = 1 ");
        List<Object> args = new ArrayList<>();
        if (noKeyword != null && !noKeyword.isBlank()) {
            sql.append("AND o.outbound_no LIKE ? ");
            args.add(noKeyword.trim() + "%");
        }
        if (from != null) {
            sql.append("AND o.outbound_time >= ? ");
            args.add(from);
        }
        if (to != null) {
            sql.append("AND o.outbound_time < ? ");
            args.add(to);
        }
        sql.append("ORDER BY o.outbound_time DESC, o.outbound_id DESC");
        return jdbcTemplate.query(sql.toString(), ORDER_MAPPER, args.toArray());
    }

    public Optional<OutboundOrder> findById(long outboundId) {
        List<OutboundOrder> list = jdbcTemplate.query(
                ORDER_SELECT + "WHERE o.outbound_id = ?", ORDER_MAPPER, outboundId);
        return list.stream().findFirst();
    }

    public List<OutboundDetail> findDetailsByOrderId(long outboundId) {
        String sql = "SELECT d.outbound_detail_id, d.outbound_id, d.product_id, d.outbound_quantity, "
                + "p.product_code, p.product_name, p.specification, p.unit, c.category_name "
                + "FROM outbound_order_detail d "
                + "JOIN product p ON d.product_id = p.product_id "
                + "JOIN product_category c ON p.category_id = c.category_id "
                + "WHERE d.outbound_id = ? ORDER BY d.outbound_detail_id";
        return jdbcTemplate.query(sql, DETAIL_MAPPER, outboundId);
    }
}
