package com.dnims.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 业务层通用输入校验工具。
 * 校验失败统一抛出 {@link BusinessException}，由 Controller 捕获后显示在页面上。
 */
public final class Validators {

    /** DECIMAL(10,2) 能表示的最大值。 */
    public static final BigDecimal MAX_DECIMAL_10_2 = new BigDecimal("99999999.99");

    /** 整数数量字段（入库/出库/安全库存）允许的最大值。 */
    public static final BigDecimal MAX_INTEGER_10 = new BigDecimal("99999999");

    private Validators() {
    }

    /** 必填文本：去除首尾空白后不能为空，并限制最大长度。 */
    public static String requireText(String value, String label, int maxLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new BusinessException(label + "不能为空");
        }
        String text = value.trim();
        if (text.length() > maxLength) {
            throw new BusinessException(label + "长度不能超过 " + maxLength + " 个字符");
        }
        return text;
    }

    /** 选填文本：空白转为 null，避免把空字符串写入数据库。 */
    public static String optionalText(String value, String label, int maxLength) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String text = value.trim();
        if (text.length() > maxLength) {
            throw new BusinessException(label + "长度不能超过 " + maxLength + " 个字符");
        }
        return text;
    }

    /**
     * 校验 DECIMAL(10,2) 数值：非空、最多两位小数、范围合法。
     *
     * @param minExclusive true 表示必须严格大于 min（用于数量 &gt; 0），false 表示允许等于 min
     */
    public static BigDecimal requireDecimal(BigDecimal value, String label, BigDecimal min,
                                            BigDecimal max, boolean minExclusive) {
        if (value == null) {
            throw new BusinessException(label + "不能为空");
        }
        if (value.stripTrailingZeros().scale() > 2) {
            throw new BusinessException(label + "最多保留两位小数");
        }
        int cmpMin = value.compareTo(min);
        if (minExclusive && cmpMin <= 0) {
            throw new BusinessException(label + "必须大于 " + plain(min));
        }
        if (!minExclusive && cmpMin < 0) {
            throw new BusinessException(label + "不能小于 " + plain(min));
        }
        if (max != null && value.compareTo(max) > 0) {
            throw new BusinessException(label + "不能超过 " + plain(max));
        }
        return value;
    }

    /**
     * 校验整数数量字段：非空、必须为整数（不允许小数）、范围合法。
     * 商品数量（入库、出库、安全库存）统一按整数计量。
     *
     * @param minExclusive true 表示必须严格大于 min（用于数量 &gt; 0），false 表示允许等于 min
     */
    public static BigDecimal requireInteger(BigDecimal value, String label, BigDecimal min,
                                            BigDecimal max, boolean minExclusive) {
        if (value == null) {
            throw new BusinessException(label + "不能为空");
        }
        if (value.stripTrailingZeros().scale() > 0) {
            throw new BusinessException(label + "必须为整数");
        }
        int cmpMin = value.compareTo(min);
        if (minExclusive && cmpMin <= 0) {
            throw new BusinessException(label + "必须大于 " + plain(min));
        }
        if (!minExclusive && cmpMin < 0) {
            throw new BusinessException(label + "不能小于 " + plain(min));
        }
        if (max != null && value.compareTo(max) > 0) {
            throw new BusinessException(label + "不能超过 " + plain(max));
        }
        return value.setScale(0, RoundingMode.UNNECESSARY);
    }

    /** 状态类字段只能为 0 或 1。 */
    public static int requireStatus(Integer value, String label) {
        if (value == null) {
            throw new BusinessException("请选择" + label);
        }
        if (value != 0 && value != 1) {
            throw new BusinessException(label + "取值不合法");
        }
        return value;
    }

    /**
     * 密码策略：8-64 位，至少包含一个字母和一个数字，并校验两次输入一致。
     * 仅用于新增用户或重置密码，数据库只保存 bcrypt 哈希。
     */
    public static void validatePassword(String password, String confirmPassword) {
        if (password == null || password.isEmpty()) {
            throw new BusinessException("密码不能为空");
        }
        if (password.length() < 8 || password.length() > 64) {
            throw new BusinessException("密码长度需为 8-64 位");
        }
        if (!password.matches(".*[A-Za-z].*") || !password.matches(".*[0-9].*")) {
            throw new BusinessException("密码必须同时包含字母和数字");
        }
        if (!password.equals(confirmPassword)) {
            throw new BusinessException("两次输入的密码不一致");
        }
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}
