package com.dnims.repository;

import com.dnims.model.InboundDetail;
import com.dnims.model.InboundOrder;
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
 * 入库单 inbound_order 与入库明细 inbound_order_detail 的数据访问。
 */
@Repository
public class InboundRepository {

    private static final String ORDER_SELECT =
            "SELECT o.inbound_id, o.inbound_no, o.inbound_time, o.inbound_user_id, o.inbound_remark, o.created_at, "
                    + "u.username AS operator_username, u.real_name AS operator_name, "
                    + "(SELECT COUNT(*) FROM inbound_order_detail d WHERE d.inbound_id = o.inbound_id) AS item_count, "
                    + "(SELECT COALESCE(SUM(d.inbound_quantity), 0) FROM inbound_order_detail d "
                    + " WHERE d.inbound_id = o.inbound_id) AS total_quantity "
                    + "FROM inbound_order o JOIN sys_user u ON o.inbound_user_id = u.user_id ";

    private static final RowMapper<InboundOrder> ORDER_MAPPER = (rs, rowNum) -> {
        InboundOrder o = new InboundOrder();
        o.setInboundId(rs.getLong("inbound_id"));
        o.setInboundNo(rs.getString("inbound_no"));
        o.setInboundTime(rs.getObject("inbound_time", LocalDateTime.class));
        o.setInboundUserId(rs.getLong("inbound_user_id"));
        o.setInboundRemark(rs.getString("inbound_remark"));
        o.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
        o.setOperatorUsername(rs.getString("operator_username"));
        o.setOperatorName(rs.getString("operator_name"));
        o.setItemCount(rs.getLong("item_count"));
        o.setTotalQuantity(rs.getBigDecimal("total_quantity"));
        return o;
    };

    private static final RowMapper<InboundDetail> DETAIL_MAPPER = (rs, rowNum) -> {
        InboundDetail d = new InboundDetail();
        d.setInboundDetailId(rs.getLong("inbound_detail_id"));
        d.setInboundId(rs.getLong("inbound_id"));
        d.setProductId(rs.getLong("product_id"));
        d.setInboundQuantity(rs.getBigDecimal("inbound_quantity"));
        d.setUnitPrice(rs.getBigDecimal("unit_price"));
        d.setProductCode(rs.getString("product_code"));
        d.setProductName(rs.getString("product_name"));
        d.setSpecification(rs.getString("specification"));
        d.setUnit(rs.getString("unit"));
        d.setCategoryName(rs.getString("category_name"));
        return d;
    };

    private final JdbcTemplate jdbcTemplate;

    public InboundRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 新增入库单主表，返回自增主键 inbound_id。 */
    public long insertOrder(InboundOrder order) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO inbound_order (inbound_no, inbound_time, inbound_user_id, inbound_remark) "
                            + "VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, order.getInboundNo());
            ps.setObject(2, order.getInboundTime());
            ps.setLong(3, order.getInboundUserId());
            ps.setString(4, order.getInboundRemark());
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("新增入库单后未取得主键");
        }
        return key.longValue();
    }

    public int insertDetail(InboundDetail detail) {
        return jdbcTemplate.update(
                "INSERT INTO inbound_order_detail (inbound_id, product_id, inbound_quantity, unit_price) "
                        + "VALUES (?, ?, ?, ?)",
                detail.getInboundId(), detail.getProductId(), detail.getInboundQuantity(), detail.getUnitPrice());
    }

    /**
     * 查询以 prefix 开头的最大入库单号（按长度、字典序倒序），用于生成当日流水号。
     */
    public String findMaxNoByPrefix(String prefix) {
        List<String> list = jdbcTemplate.queryForList(
                "SELECT inbound_no FROM inbound_order WHERE inbound_no LIKE ? "
                        + "ORDER BY LENGTH(inbound_no) DESC, inbound_no DESC LIMIT 1",
                String.class, prefix + "%");
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 条件查询入库单。
     *
     * @param noKeyword 入库单号前缀，可空
     * @param from      入库时间下界（含），可空
     * @param to        入库时间上界（不含），可空
     */
    public List<InboundOrder> search(String noKeyword, LocalDateTime from, LocalDateTime to) {
        StringBuilder sql = new StringBuilder(ORDER_SELECT).append("WHERE 1 = 1 ");
        List<Object> args = new ArrayList<>();
        if (noKeyword != null && !noKeyword.isBlank()) {
            sql.append("AND o.inbound_no LIKE ? ");
            args.add(noKeyword.trim() + "%");
        }
        if (from != null) {
            sql.append("AND o.inbound_time >= ? ");
            args.add(from);
        }
        if (to != null) {
            sql.append("AND o.inbound_time < ? ");
            args.add(to);
        }
        sql.append("ORDER BY o.inbound_time DESC, o.inbound_id DESC");
        return jdbcTemplate.query(sql.toString(), ORDER_MAPPER, args.toArray());
    }

    public Optional<InboundOrder> findById(long inboundId) {
        List<InboundOrder> list = jdbcTemplate.query(
                ORDER_SELECT + "WHERE o.inbound_id = ?", ORDER_MAPPER, inboundId);
        return list.stream().findFirst();
    }

    public List<InboundDetail> findDetailsByOrderId(long inboundId) {
        String sql = "SELECT d.inbound_detail_id, d.inbound_id, d.product_id, d.inbound_quantity, d.unit_price, "
                + "p.product_code, p.product_name, p.specification, p.unit, c.category_name "
                + "FROM inbound_order_detail d "
                + "JOIN product p ON d.product_id = p.product_id "
                + "JOIN product_category c ON p.category_id = c.category_id "
                + "WHERE d.inbound_id = ? ORDER BY d.inbound_detail_id";
        return jdbcTemplate.query(sql, DETAIL_MAPPER, inboundId);
    }
}
