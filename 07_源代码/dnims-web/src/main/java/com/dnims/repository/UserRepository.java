package com.dnims.repository;

import com.dnims.model.SysUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

/**
 * 用户表 sys_user 的数据访问。
 */
@Repository
public class UserRepository {

    private static final String COLUMNS =
            "user_id, username, password_hash, real_name, role, user_status, created_at, updated_at";

    private static final RowMapper<SysUser> ROW_MAPPER = (rs, rowNum) -> {
        SysUser user = new SysUser();
        user.setUserId(rs.getLong("user_id"));
        user.setUsername(rs.getString("username"));
        user.setPasswordHash(rs.getString("password_hash"));
        user.setRealName(rs.getString("real_name"));
        user.setRole(rs.getString("role"));
        user.setUserStatus(rs.getInt("user_status"));
        user.setCreatedAt(rs.getObject("created_at", java.time.LocalDateTime.class));
        user.setUpdatedAt(rs.getObject("updated_at", java.time.LocalDateTime.class));
        return user;
    };

    private final JdbcTemplate jdbcTemplate;

    public UserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<SysUser> findByUsername(String username) {
        List<SysUser> list = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM sys_user WHERE username = ?", ROW_MAPPER, username);
        return list.stream().findFirst();
    }

    public Optional<SysUser> findById(long userId) {
        List<SysUser> list = jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM sys_user WHERE user_id = ?", ROW_MAPPER, userId);
        return list.stream().findFirst();
    }

    public List<SysUser> findAll() {
        return jdbcTemplate.query(
                "SELECT " + COLUMNS + " FROM sys_user ORDER BY user_id", ROW_MAPPER);
    }

    public int countByUsername(String username, Long excludeUserId) {
        if (excludeUserId == null) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, username);
            return count == null ? 0 : count;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = ? AND user_id <> ?", Integer.class, username, excludeUserId);
        return count == null ? 0 : count;
    }

    public int countActiveAdmins() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE role = 'ADMIN' AND user_status = 1", Integer.class);
        return count == null ? 0 : count;
    }

    public long insert(SysUser user) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO sys_user (username, password_hash, real_name, role, user_status) VALUES (?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getPasswordHash());
            ps.setString(3, user.getRealName());
            ps.setString(4, user.getRole());
            ps.setInt(5, user.getUserStatus());
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("新增用户后未取得主键");
        }
        return key.longValue();
    }

    public int updateBasicInfo(long userId, String realName, String role, int userStatus) {
        return jdbcTemplate.update(
                "UPDATE sys_user SET real_name = ?, role = ?, user_status = ? WHERE user_id = ?",
                realName, role, userStatus, userId);
    }

    public int updatePassword(long userId, String passwordHash) {
        return jdbcTemplate.update(
                "UPDATE sys_user SET password_hash = ? WHERE user_id = ?", passwordHash, userId);
    }
}
