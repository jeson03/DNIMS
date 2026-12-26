-- ============================================================
-- 日用品库存管理系统 初始化示例数据
-- 前置：先执行 01_schema.sql
-- 说明：
--   1. 密码字段保存 bcrypt 哈希，不保存明文。
--   2. 演示账号初始密码：
--        admin    / Admin@123    （管理员）
--        operator / Operator@123 （库存操作员）
--        viewer   / Viewer@123   （查询人员）
--   3. 商品初始库存为 0，再通过示例入库单、出库单明细形成当前库存，
--      最后按“入库合计 - 出库合计”核对回写商品库存，保证演示数据一致。
-- ============================================================

SET NAMES utf8mb4;
USE `dnims`;

START TRANSACTION;

-- 用户（bcrypt 哈希，cost=12）
INSERT INTO `sys_user`
  (`user_id`, `username`, `password_hash`, `real_name`, `role`, `user_status`)
VALUES
  (1, 'admin', '$2b$12$rZ8z9oxOLfRDSVmvjyXQTesEtQSND28aW7fw5w2tT1dfgzEStQ0Zi', '系统管理员', 'ADMIN', 1),
  (2, 'operator', '$2b$12$V8NI5UfFqLJ1WqeH4wUaUuubC7wk/81CmbeVNleP5wmWWYdYSA8Ra', '库存操作员', 'OPERATOR', 1),
  (3, 'viewer', '$2b$12$EnY3bnPBRtHu7B1hE0MV0OXger26UND3A.xg/1aylkNGxJVsmFdNu', '查询人员', 'VIEWER', 1);

-- 商品分类
INSERT INTO `product_category` (`category_id`, `category_name`, `category_desc`) VALUES
  (1, '清洁用品', '洗衣液、洗洁精、洁厕灵等家庭清洁日用品'),
  (2, '个人护理', '牙膏、牙刷、洗发水、沐浴露等个人护理用品'),
  (3, '厨房用品', '垃圾袋、保鲜膜、一次性手套等厨房日用耗材'),
  (4, '纸品湿巾', '抽纸、卷纸、湿巾等纸品和湿巾类商品');

-- 商品（初始库存统一为 0，由后续入库明细形成）
INSERT INTO `product`
  (`product_id`, `product_code`, `product_name`, `category_id`, `specification`, `unit`, `unit_price`, `stock_quantity`, `safety_stock`, `product_status`)
VALUES
  (1, 'P001', '洗衣液', 1, '500ml/瓶', '瓶', 19.90, 0.00, 20.00, 1),
  (2, 'P002', '洗洁精', 1, '500g/瓶', '瓶', 9.90, 0.00, 15.00, 1),
  (3, 'P003', '洁厕灵', 1, '500ml/瓶', '瓶', 8.50, 0.00, 10.00, 1),
  (4, 'P004', '牙膏', 2, '120g/支', '支', 12.80, 0.00, 20.00, 1),
  (5, 'P005', '牙刷', 2, '软毛/支', '支', 6.50, 0.00, 30.00, 1),
  (6, 'P006', '洗发水', 2, '400ml/瓶', '瓶', 29.90, 0.00, 15.00, 1),
  (7, 'P007', '沐浴露', 2, '500ml/瓶', '瓶', 25.90, 0.00, 12.00, 1),
  (8, 'P008', '抽纸', 4, '3层/包', '包', 4.50, 0.00, 40.00, 1),
  (9, 'P009', '卷纸', 4, '10卷/提', '提', 18.90, 0.00, 15.00, 1),
  (10, 'P010', '湿巾', 4, '80抽/包', '包', 7.90, 0.00, 25.00, 1),
  (11, 'P011', '垃圾袋', 3, '45cm×50cm/卷', '卷', 5.50, 0.00, 20.00, 1),
  (12, 'P012', '保鲜膜', 3, '30cm/卷', '卷', 9.90, 0.00, 10.00, 1),
  (13, 'P013', '一次性手套', 3, '100只/盒', '盒', 12.00, 0.00, 8.00, 1);

-- 示例入库单 1（2026-12-01）
INSERT INTO `inbound_order`
  (`inbound_id`, `inbound_no`, `inbound_time`, `inbound_user_id`, `inbound_remark`)
VALUES
  (1, 'IN20261201001', '2026-12-01 09:00:00', 2, '期初首批日用品入库');

INSERT INTO `inbound_order_detail`
  (`inbound_detail_id`, `inbound_id`, `product_id`, `inbound_quantity`, `unit_price`)
VALUES
  (1, 1, 1, 50.00, 18.50),
  (2, 1, 2, 40.00, 9.00),
  (3, 1, 4, 60.00, 12.00),
  (4, 1, 8, 100.00, 4.20),
  (5, 1, 11, 50.00, 5.00);

-- 示例入库单 2（2026-12-05）
INSERT INTO `inbound_order`
  (`inbound_id`, `inbound_no`, `inbound_time`, `inbound_user_id`, `inbound_remark`)
VALUES
  (2, 'IN20261205001', '2026-12-05 10:30:00', 2, '补充日用品入库');

INSERT INTO `inbound_order_detail`
  (`inbound_detail_id`, `inbound_id`, `product_id`, `inbound_quantity`, `unit_price`)
VALUES
  (6, 2, 3, 30.00, 8.00),
  (7, 2, 5, 80.00, 6.00),
  (8, 2, 6, 35.00, 28.00),
  (9, 2, 7, 30.00, 24.00),
  (10, 2, 9, 40.00, 17.50),
  (11, 2, 10, 60.00, 7.20),
  (12, 2, 12, 25.00, 9.00),
  (13, 2, 13, 20.00, 11.00);

-- 示例出库单 1（2026-12-10）
INSERT INTO `outbound_order`
  (`outbound_id`, `outbound_no`, `outbound_time`, `outbound_user_id`, `outbound_remark`)
VALUES
  (1, 'OUT20261210001', '2026-12-10 14:20:00', 2, '日常领用出库');

INSERT INTO `outbound_order_detail`
  (`outbound_detail_id`, `outbound_id`, `product_id`, `outbound_quantity`)
VALUES
  (1, 1, 1, 35.00),
  (2, 1, 4, 45.00),
  (3, 1, 8, 65.00),
  (4, 1, 11, 33.00),
  (5, 1, 12, 18.00);

-- 示例出库单 2（2026-12-15）
INSERT INTO `outbound_order`
  (`outbound_id`, `outbound_no`, `outbound_time`, `outbound_user_id`, `outbound_remark`)
VALUES
  (2, 'OUT20261215001', '2026-12-15 09:45:00', 2, '门店日常补货出库');

INSERT INTO `outbound_order_detail`
  (`outbound_detail_id`, `outbound_id`, `product_id`, `outbound_quantity`)
VALUES
  (6, 2, 2, 20.00),
  (7, 2, 3, 15.00),
  (8, 2, 5, 42.00),
  (9, 2, 6, 20.00),
  (10, 2, 9, 25.00),
  (11, 2, 10, 40.00),
  (12, 2, 13, 12.00);

-- 仅用于初始化：按“入库数量合计 - 出库数量合计”回写示例商品当前库存
UPDATE `product` p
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
SET p.`stock_quantity` = COALESCE(i.total_in, 0) - COALESCE(o.total_out, 0);

COMMIT;

-- 初始化结果概览
SELECT 'sys_user' AS table_name, COUNT(*) AS row_count FROM `sys_user`
UNION ALL SELECT 'product_category', COUNT(*) FROM `product_category`
UNION ALL SELECT 'product', COUNT(*) FROM `product`
UNION ALL SELECT 'inbound_order', COUNT(*) FROM `inbound_order`
UNION ALL SELECT 'inbound_order_detail', COUNT(*) FROM `inbound_order_detail`
UNION ALL SELECT 'outbound_order', COUNT(*) FROM `outbound_order`
UNION ALL SELECT 'outbound_order_detail', COUNT(*) FROM `outbound_order_detail`;
