package com.dnims.common;

/**
 * 系统角色常量，与 sys_user.role 的 CHECK 约束保持一致。
 */
public final class Roles {

    public static final String ADMIN = "ADMIN";
    public static final String OPERATOR = "OPERATOR";
    public static final String VIEWER = "VIEWER";

    private Roles() {
    }

    public static boolean isValid(String role) {
        return ADMIN.equals(role) || OPERATOR.equals(role) || VIEWER.equals(role);
    }

    public static String label(String role) {
        if (role == null) {
            return "";
        }
        return switch (role) {
            case ADMIN -> "管理员";
            case OPERATOR -> "库存操作员";
            case VIEWER -> "查询人员";
            default -> role;
        };
    }
}
