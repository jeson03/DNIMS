package com.dnims.repository;

import com.dnims.model.ProductCategory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 商品分类表 product_category 的数据访问。
 */
@Repository
public class CategoryRepository {

    private static final RowMapper<ProductCategory> ROW_MAPPER = (rs, rowNum) -> {
        ProductCategory category = new ProductCategory();
        category.setCategoryId(rs.getLong("category_id"));
        category.setCategoryName(rs.getString("category_name"));
        category.setCategoryDesc(rs.getString("category_desc"));
        category.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
        category.setUpdatedAt(rs.getObject("updated_at", LocalDateTime.class));
        category.setProductCount(rs.getLong("product_count"));
        return category;
    };

    private final JdbcTemplate jdbcTemplate;

    public CategoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 查询全部分类，并统计每个分类下的商品数量（课程数据量小，用相关子查询即可）。 */
    public List<ProductCategory> findAll() {
        String sql = "SELECT c.category_id, c.category_name, c.category_desc, c.created_at, c.updated_at, "
                + "(SELECT COUNT(*) FROM product p WHERE p.category_id = c.category_id) AS product_count "
                + "FROM product_category c ORDER BY c.category_id";
        return jdbcTemplate.query(sql, ROW_MAPPER);
    }

    public Optional<ProductCategory> findById(long categoryId) {
        String sql = "SELECT c.category_id, c.category_name, c.category_desc, c.created_at, c.updated_at, "
                + "(SELECT COUNT(*) FROM product p WHERE p.category_id = c.category_id) AS product_count "
                + "FROM product_category c WHERE c.category_id = ?";
        return jdbcTemplate.query(sql, ROW_MAPPER, categoryId).stream().findFirst();
    }

    public int countByName(String categoryName, Long excludeCategoryId) {
        if (excludeCategoryId == null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM product_category WHERE category_name = ?", Integer.class, categoryName);
            return count == null ? 0 : count;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_category WHERE category_name = ? AND category_id <> ?",
                Integer.class, categoryName, excludeCategoryId);
        return count == null ? 0 : count;
    }

    public int countProducts(long categoryId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product WHERE category_id = ?", Integer.class, categoryId);
        return count == null ? 0 : count;
    }

    public long insert(ProductCategory category) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO product_category (category_name, category_desc) VALUES (?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, category.getCategoryName());
            ps.setString(2, category.getCategoryDesc());
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("新增商品分类后未取得主键");
        }
        return key.longValue();
    }

    public int update(long categoryId, String categoryName, String categoryDesc) {
        return jdbcTemplate.update(
                "UPDATE product_category SET category_name = ?, category_desc = ? WHERE category_id = ?",
                categoryName, categoryDesc, categoryId);
    }

    public int deleteById(long categoryId) {
        return jdbcTemplate.update("DELETE FROM product_category WHERE category_id = ?", categoryId);
    }
}
