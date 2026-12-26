-- ============================================================
-- 日用品库存管理系统 常用业务查询与统计 SQL
-- 前置：01_schema.sql、02_seed_data.sql
-- 说明：包含库存查询、低库存预警、出入库记录、期间统计、
--       库存概览及库存一致性核对查询
-- ============================================================

SET NAMES utf8mb4;
USE `dnims`;

-- ------------------------------------------------------------
-- 1. 库存查询：启用商品当前库存列表
-- ------------------------------------------------------------
SELECT '1. 库存查询' AS query_name;

SELECT p.`product_code`   AS 商品编码,
       p.`product_name`   AS 商品名称,
       c.`category_name`  AS 商品分类,
       p.`specification`  AS 规格型号,
       p.`unit`           AS 单位,
       p.`stock_quantity` AS 当前库存,
       p.`safety_stock`   AS 安全库存,
       CASE WHEN p.`stock_quantity` <= p.`safety_stock` THEN '是' ELSE '否' END AS 是否低库存
FROM `product` p
JOIN `product_category` c ON p.`category_id` = c.`category_id`
WHERE p.`product_status` = 1
ORDER BY p.`product_code`;

-- ------------------------------------------------------------
-- 2. 库存查询：按分类与商品名称筛选示例
-- ------------------------------------------------------------
SELECT '2. 按分类/名称筛选库存（个人护理 + 名称含“水”）' AS query_name;

SELECT p.`product_code`   AS 商品编码,
       p.`product_name`   AS 商品名称,
       c.`category_name`  AS 商品分类,
       p.`unit`           AS 单位,
       p.`stock_quantity` AS 当前库存,
       p.`safety_stock`   AS 安全库存
FROM `product` p
JOIN `product_category` c ON p.`category_id` = c.`category_id`
WHERE p.`product_status` = 1
  AND c.`category_name` = '个人护理'
  AND p.`product_name` LIKE '%水%'
ORDER BY p.`stock_quantity` DESC;

-- ------------------------------------------------------------
-- 3. 低库存预警：当前库存 <= 安全库存的启用商品
-- ------------------------------------------------------------
SELECT '3. 低库存预警' AS query_name;

SELECT p.`product_code`   AS 商品编码,
       p.`product_name`   AS 商品名称,
       c.`category_name`  AS 商品分类,
       p.`unit`           AS 单位,
       p.`stock_quantity` AS 当前库存,
       p.`safety_stock`   AS 安全库存,
       (p.`safety_stock` - p.`stock_quantity`) AS 短缺数量
FROM `product` p
JOIN `product_category` c ON p.`category_id` = c.`category_id`
WHERE p.`product_status` = 1
  AND p.`stock_quantity` <= p.`safety_stock`
ORDER BY 短缺数量 DESC, p.`product_code`;

-- ------------------------------------------------------------
-- 4. 库存概览统计
-- ------------------------------------------------------------
SELECT '4. 库存概览统计' AS query_name;

SELECT COUNT(*) AS 启用商品总数,
       SUM(CASE WHEN `stock_quantity` > 0 THEN 1 ELSE 0 END) AS 有库存商品数,
       SUM(CASE WHEN `stock_quantity` <= `safety_stock` THEN 1 ELSE 0 END) AS 低库存预警商品数,
       SUM(`stock_quantity`) AS 库存数量合计
FROM `product`
WHERE `product_status` = 1;

-- ------------------------------------------------------------
-- 5. 业务记录查询：入库记录（按时间范围）
-- ------------------------------------------------------------
SELECT '5. 入库记录查询（2026-12-01 至 2026-12-20）' AS query_name;

SELECT o.`inbound_no`      AS 入库单号,
       o.`inbound_time`    AS 入库时间,
       u.`real_name`       AS 经办人,
       p.`product_code`    AS 商品编码,
       p.`product_name`    AS 商品名称,
       d.`inbound_quantity` AS 入库数量,
       d.`unit_price`      AS 参考单价,
       o.`inbound_remark`  AS 备注
FROM `inbound_order` o
JOIN `inbound_order_detail` d ON o.`inbound_id` = d.`inbound_id`
JOIN `product` p ON d.`product_id` = p.`product_id`
JOIN `sys_user` u ON o.`inbound_user_id` = u.`user_id`
WHERE o.`inbound_time` >= '2026-12-01 00:00:00'
  AND o.`inbound_time` < '2026-12-21 00:00:00'
ORDER BY o.`inbound_time` DESC, o.`inbound_no`, p.`product_code`;

-- ------------------------------------------------------------
-- 6. 业务记录查询：出库记录（按时间范围）
-- ------------------------------------------------------------
SELECT '6. 出库记录查询（2026-12-10 至 2026-12-21）' AS query_name;

SELECT o.`outbound_no`      AS 出库单号,
       o.`outbound_time`    AS 出库时间,
       u.`real_name`        AS 经办人,
       p.`product_code`     AS 商品编码,
       p.`product_name`     AS 商品名称,
       d.`outbound_quantity` AS 出库数量,
       o.`outbound_remark`  AS 备注
FROM `outbound_order` o
JOIN `outbound_order_detail` d ON o.`outbound_id` = d.`outbound_id`
JOIN `product` p ON d.`product_id` = p.`product_id`
JOIN `sys_user` u ON o.`outbound_user_id` = u.`user_id`
WHERE o.`outbound_time` >= '2026-12-10 00:00:00'
  AND o.`outbound_time` < '2026-12-21 00:00:00'
ORDER BY o.`outbound_time` DESC, o.`outbound_no`, p.`product_code`;

-- ------------------------------------------------------------
-- 7. 期间出入库数量统计（按商品，分别汇总后组合，避免多对多重复）
-- ------------------------------------------------------------
SELECT '7. 2026-12-01 至 2026-12-20 各商品出入库数量统计' AS query_name;

SELECT p.`product_code` AS 商品编码,
       p.`product_name` AS 商品名称,
       COALESCE(i.total_in, 0)  AS 入库数量合计,
       COALESCE(o.total_out, 0) AS 出库数量合计,
       COALESCE(i.total_in, 0) - COALESCE(o.total_out, 0) AS 净变化
FROM `product` p
LEFT JOIN (
  SELECT d.`product_id`, SUM(d.`inbound_quantity`) AS total_in
  FROM `inbound_order_detail` d
  JOIN `inbound_order` o ON d.`inbound_id` = o.`inbound_id`
  WHERE o.`inbound_time` >= '2026-12-01 00:00:00'
    AND o.`inbound_time` < '2026-12-20 00:00:00'
  GROUP BY d.`product_id`
) i ON p.`product_id` = i.`product_id`
LEFT JOIN (
  SELECT d.`product_id`, SUM(d.`outbound_quantity`) AS total_out
  FROM `outbound_order_detail` d
  JOIN `outbound_order` o ON d.`outbound_id` = o.`outbound_id`
  WHERE o.`outbound_time` >= '2026-12-01 00:00:00'
    AND o.`outbound_time` < '2026-12-20 00:00:00'
  GROUP BY d.`product_id`
) o ON p.`product_id` = o.`product_id`
WHERE COALESCE(i.total_in, 0) > 0 OR COALESCE(o.total_out, 0) > 0
ORDER BY p.`product_code`;

-- ------------------------------------------------------------
-- 8. 期间出入库总量统计
-- ------------------------------------------------------------
SELECT '8. 2026-12-01 至 2026-12-20 出入库总量' AS query_name;

SELECT (SELECT COALESCE(SUM(d.`inbound_quantity`), 0)
        FROM `inbound_order_detail` d
        JOIN `inbound_order` o ON d.`inbound_id` = o.`inbound_id`
        WHERE o.`inbound_time` >= '2026-12-01 00:00:00'
          AND o.`inbound_time` < '2026-12-20 00:00:00') AS 入库数量合计,
       (SELECT COALESCE(SUM(d.`outbound_quantity`), 0)
        FROM `outbound_order_detail` d
        JOIN `outbound_order` o ON d.`outbound_id` = o.`outbound_id`
        WHERE o.`outbound_time` >= '2026-12-01 00:00:00'
          AND o.`outbound_time` < '2026-12-20 00:00:00') AS 出库数量合计;

-- ------------------------------------------------------------
-- 9. 库存一致性核对：商品当前库存 vs 入库合计 - 出库合计
--    预期返回 0 行
-- ------------------------------------------------------------
SELECT '9. 库存与业务明细一致性核对（预期 0 行不一致）' AS query_name;

SELECT p.`product_code`,
       p.`product_name`,
       p.`stock_quantity` AS recorded_stock,
       COALESCE(i.total_in, 0) - COALESCE(o.total_out, 0) AS calculated_stock,
       p.`stock_quantity` - (COALESCE(i.total_in, 0) - COALESCE(o.total_out, 0)) AS diff
FROM `product` p
LEFT JOIN (
  SELECT `product_id`, SUM(`inbound_quantity`) AS total_in
  FROM `inbound_order_detail`
  GROUP BY `product_id`
) i ON p.`product_id` = i.`product_id`
LEFT JOIN (
  SELECT `product_id`, SUM(`outbound_quantity`) AS total_out
  FROM `outbound_order_detail`
  GROUP BY `product_id`
) o ON p.`product_id` = o.`product_id`
WHERE p.`stock_quantity` <> COALESCE(i.total_in, 0) - COALESCE(o.total_out, 0);
