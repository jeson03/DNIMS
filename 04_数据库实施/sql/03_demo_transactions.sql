-- ============================================================
-- 日用品库存管理系统 入库/出库事务演示脚本
-- 前置：先执行 01_schema.sql、02_seed_data.sql
-- 说明：
--   1. 本脚本用纯 SQL 演示单据写入与库存更新在同一事务中的做法。
--   2. 实际应用代码在每次 UPDATE 后必须检查受影响行数是否为 1；
--      若为 0（商品不存在、已停用或库存不足），必须 ROLLBACK 并返回错误提示。
--   3. 脚本分为：入库成功提交、出库成功提交、超库存出库回滚 三部分。
-- ============================================================

SET NAMES utf8mb4;
USE `dnims`;

-- ------------------------------------------------------------
-- 一、入库事务示例：入库单 IN20261220001（P001 入库 10，P004 入库 5）
-- ------------------------------------------------------------
START TRANSACTION;

INSERT INTO `inbound_order`
  (`inbound_no`, `inbound_time`, `inbound_user_id`, `inbound_remark`)
VALUES
  ('IN20261220001', '2026-12-20 10:00:00', 2, '演示：事务入库');

SET @inbound_id_demo = LAST_INSERT_ID();

INSERT INTO `inbound_order_detail`
  (`inbound_id`, `product_id`, `inbound_quantity`, `unit_price`)
VALUES
  (@inbound_id_demo, 1, 10.00, 18.00),
  (@inbound_id_demo, 4, 5.00, 12.00);

-- 增加库存：P001 +10
UPDATE `product`
SET `stock_quantity` = `stock_quantity` + 10.00
WHERE `product_id` = 1
  AND `product_status` = 1;
SET @inbound_rows_p001 = ROW_COUNT();

-- 增加库存：P004 +5
UPDATE `product`
SET `stock_quantity` = `stock_quantity` + 5.00
WHERE `product_id` = 4
  AND `product_status` = 1;
SET @inbound_rows_p004 = ROW_COUNT();

COMMIT;

SELECT '入库成功' AS result,
       @inbound_id_demo AS inbound_id,
       @inbound_rows_p001 AS affected_p001,
       @inbound_rows_p004 AS affected_p004;

SELECT `product_id`, `product_code`, `product_name`, `stock_quantity`
FROM `product`
WHERE `product_id` IN (1, 4)
ORDER BY `product_id`;

-- ------------------------------------------------------------
-- 二、出库事务示例：出库单 OUT20261220001（P008 出库 10，P013 出库 2）
-- ------------------------------------------------------------
START TRANSACTION;

INSERT INTO `outbound_order`
  (`outbound_no`, `outbound_time`, `outbound_user_id`, `outbound_remark`)
VALUES
  ('OUT20261220001', '2026-12-20 15:30:00', 2, '演示：事务出库');

SET @outbound_id_demo = LAST_INSERT_ID();

-- 带条件的原子扣减：库存不足或商品停用时受影响行数为 0
UPDATE `product`
SET `stock_quantity` = `stock_quantity` - 10.00
WHERE `product_id` = 8
  AND `product_status` = 1
  AND `stock_quantity` >= 10.00;
SET @outbound_rows_p008 = ROW_COUNT();

UPDATE `product`
SET `stock_quantity` = `stock_quantity` - 2.00
WHERE `product_id` = 13
  AND `product_status` = 1
  AND `stock_quantity` >= 2.00;
SET @outbound_rows_p013 = ROW_COUNT();

-- 扣减全部成功后写入出库明细，再提交事务
INSERT INTO `outbound_order_detail`
  (`outbound_id`, `product_id`, `outbound_quantity`)
VALUES
  (@outbound_id_demo, 8, 10.00),
  (@outbound_id_demo, 13, 2.00);

COMMIT;

SELECT '出库成功' AS result,
       @outbound_id_demo AS outbound_id,
       @outbound_rows_p008 AS affected_p008,
       @outbound_rows_p013 AS affected_p013;

SELECT `product_id`, `product_code`, `product_name`, `stock_quantity`
FROM `product`
WHERE `product_id` IN (8, 13)
ORDER BY `product_id`;

-- ------------------------------------------------------------
-- 三、超库存出库回滚示例：P013 当前库存 6，尝试出库 100
--    条件更新受影响行数为 0，应用层应立即 ROLLBACK，整体不生效
-- ------------------------------------------------------------
SELECT `product_id`, `product_code`, `stock_quantity` AS stock_before_failed_outbound
FROM `product`
WHERE `product_id` = 13;

START TRANSACTION;

INSERT INTO `outbound_order`
  (`outbound_no`, `outbound_time`, `outbound_user_id`, `outbound_remark`)
VALUES
  ('OUT20261220002', '2026-12-21 09:10:00', 2, '演示：超库存出库回滚');

UPDATE `product`
SET `stock_quantity` = `stock_quantity` - 100.00
WHERE `product_id` = 13
  AND `product_status` = 1
  AND `stock_quantity` >= 100.00;
SET @failed_outbound_affected_rows = ROW_COUNT();

-- 受影响行数为 0：模拟应用层检测到库存不足，回滚事务
ROLLBACK;

SELECT '超库存出库已回滚' AS result,
       @failed_outbound_affected_rows AS affected_rows,
       (SELECT COUNT(*) FROM `outbound_order` WHERE `outbound_no` = 'OUT20261220002') AS rolled_back_order_count,
       (SELECT `stock_quantity` FROM `product` WHERE `product_id` = 13) AS stock_after_rollback;
