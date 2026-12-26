-- ============================================================
-- 日用品库存管理系统 第四阶段数据库验证脚本
-- 前置：依次执行 01_schema.sql、02_seed_data.sql、03_demo_transactions.sql
-- 输出：各项检查的预期值、实际值与 PASS/FAIL 结果
-- ============================================================

SET NAMES utf8mb4;
USE `dnims`;

DROP TEMPORARY TABLE IF EXISTS `tmp_verification`;

CREATE TEMPORARY TABLE `tmp_verification` (
  `check_item` VARCHAR(120) NOT NULL,
  `expected`   VARCHAR(50)  NOT NULL,
  `actual`     VARCHAR(50)  NOT NULL
);

INSERT INTO `tmp_verification` (`check_item`, `expected`, `actual`) VALUES
  ('业务表数量', '7',
    (SELECT CAST(COUNT(*) AS CHAR) FROM information_schema.`TABLES`
     WHERE `TABLE_SCHEMA` = 'dnims' AND `TABLE_TYPE` = 'BASE TABLE')),

  ('主键约束数量', '7',
    (SELECT CAST(COUNT(*) AS CHAR) FROM information_schema.`TABLE_CONSTRAINTS`
     WHERE `CONSTRAINT_SCHEMA` = 'dnims' AND `CONSTRAINT_TYPE` = 'PRIMARY KEY')),

  ('唯一约束数量', '5',
    (SELECT CAST(COUNT(*) AS CHAR) FROM information_schema.`TABLE_CONSTRAINTS`
     WHERE `CONSTRAINT_SCHEMA` = 'dnims' AND `CONSTRAINT_TYPE` = 'UNIQUE')),

  ('外键约束数量', '7',
    (SELECT CAST(COUNT(*) AS CHAR) FROM information_schema.`TABLE_CONSTRAINTS`
     WHERE `CONSTRAINT_SCHEMA` = 'dnims' AND `CONSTRAINT_TYPE` = 'FOREIGN KEY')),

  ('CHECK 约束数量', '9',
    (SELECT CAST(COUNT(*) AS CHAR) FROM information_schema.`TABLE_CONSTRAINTS`
     WHERE `CONSTRAINT_SCHEMA` = 'dnims' AND `CONSTRAINT_TYPE` = 'CHECK')),

  ('用户数量', '3',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `sys_user`)),

  ('商品分类数量', '4',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `product_category`)),

  ('商品数量', '13',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `product`)),

  ('入库单数量（含演示入库单）', '3',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `inbound_order`)),

  ('入库明细数量（13 条初始 + 2 条演示）', '15',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `inbound_order_detail`)),

  ('出库单数量（含演示成功出库单）', '3',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `outbound_order`)),

  ('出库明细数量（12 条初始 + 2 条演示）', '14',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `outbound_order_detail`)),

  ('超库存回滚出库单残留数量', '0',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `outbound_order`
     WHERE `outbound_no` = 'OUT20261220002')),

  ('演示入库后 P001 库存', '25.00',
    (SELECT CAST(`stock_quantity` AS CHAR) FROM `product` WHERE `product_code` = 'P001')),

  ('演示入库后 P004 库存', '20.00',
    (SELECT CAST(`stock_quantity` AS CHAR) FROM `product` WHERE `product_code` = 'P004')),

  ('演示出库后 P008 库存', '25.00',
    (SELECT CAST(`stock_quantity` AS CHAR) FROM `product` WHERE `product_code` = 'P008')),
  
  ('演示出库后 P013 库存（回滚后保持 6.00）', '6.00',
    (SELECT CAST(`stock_quantity` AS CHAR) FROM `product` WHERE `product_code` = 'P013')),

  ('低库存预警商品数', '8',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `product`
     WHERE `product_status` = 1 AND `stock_quantity` <= `safety_stock`)),

  ('负库存商品数', '0',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `product` WHERE `stock_quantity` < 0)),

  ('库存与出入库明细不一致商品数', '0',
    (SELECT CAST(COUNT(*) AS CHAR) FROM (
       SELECT p.`product_id`
       FROM `product` p
       LEFT JOIN (
         SELECT `product_id`, SUM(`inbound_quantity`) AS total_in
         FROM `inbound_order_detail` GROUP BY `product_id`
       ) i ON p.`product_id` = i.`product_id`
       LEFT JOIN (
         SELECT `product_id`, SUM(`outbound_quantity`) AS total_out
         FROM `outbound_order_detail` GROUP BY `product_id`
       ) o ON p.`product_id` = o.`product_id`
       WHERE p.`stock_quantity` <> COALESCE(i.total_in, 0) - COALESCE(o.total_out, 0)
     ) AS mismatch)),

  ('入库数量不大于 0 的明细数', '0',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `inbound_order_detail` WHERE `inbound_quantity` <= 0)),

  ('出库数量不大于 0 的明细数', '0',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `outbound_order_detail` WHERE `outbound_quantity` <= 0)),

  ('启用商品数', '13',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `product` WHERE `product_status` = 1)),

  ('有库存的启用商品数', '13',
    (SELECT CAST(COUNT(*) AS CHAR) FROM `product`
     WHERE `product_status` = 1 AND `stock_quantity` > 0));

SELECT `check_item` AS 检查项,
       `expected` AS 预期值,
       `actual` AS 实际值,
       IF(`expected` = `actual`, 'PASS', 'FAIL') AS 结果
FROM `tmp_verification`;

SELECT COUNT(*) AS 检查总数,
       SUM(IF(`expected` = `actual`, 1, 0)) AS 通过数,
       SUM(IF(`expected` <> `actual`, 1, 0)) AS 失败数
FROM `tmp_verification`;

-- 列出实际建立的索引，便于与详细设计索引清单核对
SELECT `TABLE_NAME` AS 表名,
       `INDEX_NAME` AS 索引名,
       IF(`NON_UNIQUE` = 0, '唯一/主键', '普通') AS 索引类型,
       GROUP_CONCAT(`COLUMN_NAME` ORDER BY `SEQ_IN_INDEX`) AS 字段
FROM information_schema.`STATISTICS`
WHERE `TABLE_SCHEMA` = 'dnims'
GROUP BY `TABLE_NAME`, `INDEX_NAME`, `NON_UNIQUE`
ORDER BY `TABLE_NAME`, `INDEX_NAME`;

DROP TEMPORARY TABLE IF EXISTS `tmp_verification`;
