package com.dnims.repository;

import com.dnims.model.Product;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 商品表 product 的数据访问。
 * 库存字段 stock_quantity 只在此类的 increaseStock / decreaseStock 两个受控方法中修改，
 * 且必须运行在业务层 @Transactional 事务中。
 */
@Repository
public class ProductRepository {

    private static final String BASE_SELECT =
            "SELECT p.product_id, p.product_code, p.product_name, p.category_id, p.specification, p.unit, "
                    + "p.unit_price, p.stock_quantity, p.safety_stock, p.product_status, p.created_at, p.updated_at, "
                    + "c.category_name "
                    + "FROM product p JOIN product_category c ON p.category_id = c.category_id ";

    private static final RowMapper<Product> ROW_MAPPER = (rs, rowNum) -> {
        Product p = new Product();
        p.setProductId(rs.getLong("product_id"));
        p.setProductCode(rs.getString("product_code"));
        p.setProductName(rs.getString("product_name"));
        p.setCategoryId(rs.getLong("category_id"));
        p.setSpecification(rs.getString("specification"));
        p.setUnit(rs.getString("unit"));
        p.setUnitPrice(rs.getBigDecimal("unit_price"));
        p.setStockQuantity(rs.getBigDecimal("stock_quantity"));
        p.setSafetyStock(rs.getBigDecimal("safety_stock"));
        p.setProductStatus(rs.getInt("product_status"));
        p.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
        p.setUpdatedAt(rs.getObject("updated_at", LocalDateTime.class));
        p.setCategoryName(rs.getString("category_name"));
        return p;
    };

    private final JdbcTemplate jdbcTemplate;

    public ProductRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 多条件查询商品。
     *
     * @param keyword    商品编码或名称前缀（命中 idx_product_code / idx_product_name 前缀范围扫描）
     * @param categoryId 分类编号，可空
     * @param status     商品状态 1/0，可空
     * @param onlyWarning true 时仅查询启用且 stock_quantity < safety_stock 的商品
     * @param sort       排序键：code（默认）/ name / stockAsc / stockDesc，仅允许白名单取值，不直接拼接用户输入
     */
    public List<Product> search(String keyword, Long categoryId, Integer status, boolean onlyWarning, String sort) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append("WHERE 1 = 1 ");
        List<Object> args = new ArrayList<>();

        if (keyword != null && !keyword.isBlank()) {
            sql.append("AND (p.product_code LIKE ? OR p.product_name LIKE ?) ");
            String like = keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }
        if (categoryId != null) {
            sql.append("AND p.category_id = ? ");
            args.add(categoryId);
        }
        if (status != null) {
            sql.append("AND p.product_status = ? ");
            args.add(status);
        }
        if (onlyWarning) {
            sql.append("AND p.product_status = 1 AND p.stock_quantity < p.safety_stock ");
        }

        // 排序字段通过白名单映射，避免 ORDER BY 注入
        String orderBy = switch (sort == null ? "" : sort) {
            case "name" -> "p.product_name ASC, p.product_code ASC";
            case "stockAsc" -> "p.stock_quantity ASC, p.product_code ASC";
            case "stockDesc" -> "p.stock_quantity DESC, p.product_code ASC";
            default -> "p.product_code ASC";
        };
        sql.append("ORDER BY ").append(orderBy);

        return jdbcTemplate.query(sql.toString(), ROW_MAPPER, args.toArray());
    }

    public Optional<Product> findById(long productId) {
        return jdbcTemplate.query(BASE_SELECT + "WHERE p.product_id = ?", ROW_MAPPER, productId)
                .stream().findFirst();
    }

    /** 新增入库/出库单时下拉框使用的启用商品列表。 */
    public List<Product> findEnabled() {
        return jdbcTemplate.query(BASE_SELECT + "WHERE p.product_status = 1 ORDER BY p.product_code", ROW_MAPPER);
    }

    /** 低库存预警：仅启用商品且当前库存 < 安全库存（相等不算缺货），缺口大的排在前面。 */
    public List<Product> findLowStock() {
        String sql = BASE_SELECT
                + "WHERE p.product_status = 1 AND p.stock_quantity < p.safety_stock "
                + "ORDER BY (p.safety_stock - p.stock_quantity) DESC, p.product_code ASC";
        return jdbcTemplate.query(sql, ROW_MAPPER);
    }

    public long countLowStock() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product WHERE product_status = 1 AND stock_quantity < safety_stock", Long.class);
        return count == null ? 0L : count;
    }

    public long countAll() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM product", Long.class);
        return count == null ? 0L : count;
    }

    public long countActive() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product WHERE product_status = 1", Long.class);
        return count == null ? 0L : count;
    }

    /** 查询全部商品编码，用于自动生成自定义商品编码。 */
    public List<String> findAllCodes() {
        return jdbcTemplate.queryForList("SELECT product_code FROM product", String.class);
    }

    public int countByCode(String productCode, Long excludeProductId) {
        if (excludeProductId == null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM product WHERE product_code = ?", Integer.class, productCode);
            return count == null ? 0 : count;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product WHERE product_code = ? AND product_id <> ?",
                Integer.class, productCode, excludeProductId);
        return count == null ? 0 : count;
    }

    /** 商品是否已被入库明细或出库明细引用。 */
    public long countStockRecords(long productId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT (SELECT COUNT(*) FROM inbound_order_detail WHERE product_id = ?) "
                        + "+ (SELECT COUNT(*) FROM outbound_order_detail WHERE product_id = ?)",
                Long.class, productId, productId);
        return count == null ? 0L : count;
    }

    /**
     * 新增商品。库存统一从 0.00 开始，不接受外部传入的期初库存，
     * 保证库存只能通过入库业务增加。
     */
    public long insert(Product p) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO product (product_code, product_name, category_id, specification, unit, unit_price, "
                            + "stock_quantity, safety_stock, product_status) VALUES (?, ?, ?, ?, ?, ?, 0.00, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, p.getProductCode());
            ps.setString(2, p.getProductName());
            ps.setLong(3, p.getCategoryId());
            ps.setString(4, p.getSpecification());
            ps.setString(5, p.getUnit());
            ps.setBigDecimal(6, p.getUnitPrice());
            ps.setBigDecimal(7, p.getSafetyStock());
            ps.setInt(8, p.getProductStatus());
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("新增商品后未取得主键");
        }
        return key.longValue();
    }

    /** 更新商品资料：不包含 stock_quantity，库存只能由入库/出库事务变更。 */
    public int update(Product p) {
        return jdbcTemplate.update(
                "UPDATE product SET product_code = ?, product_name = ?, category_id = ?, specification = ?, "
                        + "unit = ?, unit_price = ?, safety_stock = ?, product_status = ? WHERE product_id = ?",
                p.getProductCode(), p.getProductName(), p.getCategoryId(), p.getSpecification(),
                p.getUnit(), p.getUnitPrice(), p.getSafetyStock(), p.getProductStatus(), p.getProductId());
    }

    public int deleteById(long productId) {
        return jdbcTemplate.update("DELETE FROM product WHERE product_id = ?", productId);
    }

    // ==================== 受控库存变更（只能在业务事务内调用） ====================

    /**
     * 入库增加库存。条件中带 product_status = 1，防止向停用商品入库。
     *
     * @return 受影响行数；必须为 1，否则业务层回滚事务
     */
    public int increaseStock(long productId, BigDecimal quantity) {
        return jdbcTemplate.update(
                "UPDATE product SET stock_quantity = stock_quantity + ? "
                        + "WHERE product_id = ? AND product_status = 1",
                quantity, productId);
    }

    /**
     * 出库扣减库存。使用带条件的原子更新防止并发出库导致负库存：
     * 只有 启用 且 当前库存 >= 出库数量 时才会更新成功。
     *
     * @return 受影响行数；为 0 表示商品不存在、已停用或库存不足
     */
    public int decreaseStock(long productId, BigDecimal quantity) {
        return jdbcTemplate.update(
                "UPDATE product SET stock_quantity = stock_quantity - ? "
                        + "WHERE product_id = ? AND product_status = 1 AND stock_quantity >= ?",
                quantity, productId, quantity);
    }
}
