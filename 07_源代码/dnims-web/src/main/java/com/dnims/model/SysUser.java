package com.dnims.model;

import com.dnims.common.Roles;

import java.time.LocalDateTime;

/**
 * 系统用户实体，对应表 sys_user。
 */
public class SysUser {

    private Long userId;
    private String username;
    private String passwordHash;
    private String realName;
    private String role;
    private Integer userStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public Integer getUserStatus() {
        return userStatus;
    }

    public void setUserStatus(Integer userStatus) {
        this.userStatus = userStatus;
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

    // ---------- 页面展示辅助属性 ----------

    public String getRoleLabel() {
        return Roles.label(role);
    }

    public String getStatusLabel() {
        return Integer.valueOf(1).equals(userStatus) ? "启用" : "停用";
    }

    public boolean isAdmin() {
        return Roles.ADMIN.equals(role);
    }

    public boolean isEnabled() {
        return Integer.valueOf(1).equals(userStatus);
    }

    public String getCreatedAtText() {
        return createdAt == null ? "" : createdAt.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }
}
