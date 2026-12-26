-- ============================================================
-- 日用品库存管理系统 约束与完整性负向测试脚本
-- 运行方式：必须加 --force，使某条语句按预期报错后继续执行后续测试
--   mysql --force --default-character-set=utf8mb4 -u<用户> -p < 04_数据库实施/sql/06_constraint_tests.sql
-- 说明：
--   以下每条非法写入都放在独立事务中并随后 ROLLBACK；
--   预期数据库拒绝该语句并返回对应错误，数据不会残留。
-- ============================================================

SET NAMES utf8mb4;
USE `dnims`;

SELECT '负向测试 1：重复用户名（预期 ERROR 1062）' AS test_case;
START TRANSACTION;
INSERT INTO `sys_user` (`username`, `password_hash`, `real_name`, `role`)
VALUES ('admin', 'test_hash', '重复用户测试', 'ADMIN');
ROLLBACK;

SELECT '负向测试 2：非法用户角色（预期 ERROR 3819 CHECK 约束）' AS test_case;
START TRANSACTION;
INSERT INTO `sys_user` (`username`, `password_hash`, `real_name`, `role`)
VALUES ('bad_role_user', 'test_hash', '非法角色测试', 'MANAGER');
ROLLBACK;

SELECT '负向测试 3：重复商品编码 P001（预期 ERROR 1062）' AS test_case;
START TRANSACTION;
INSERT INTO `product` (`product_code`, `product_name`, `category_id`, `unit`, `unit_price`, `safety_stock`)
VALUES ('P001', '重复编码测试商品', 1, '件', 1.00, 0.00);
ROLLBACK;

SELECT '负向测试 4：商品引用不存在的分类 999（预期 ERROR 1452 外键）' AS test_case;
START TRANSACTION;
INSERT INTO `product` (`product_code`, `product_name`, `category_id`, `unit`, `unit_price`, `safety_stock`)
VALUES ('P999', '无效分类测试商品', 999, '件', 1.00, 0.00);
ROLLBACK;

SELECT '负向测试 5：商品库存更新为负数（预期 ERROR 3819 CHECK 约束）' AS test_case;
START TRANSACTION;
UPDATE `product` SET `stock_quantity` = -1.00 WHERE `product_code` = 'P001';
ROLLBACK;

SELECT '负向测试 6：入库明细数量为 0（预期 ERROR 3819 CHECK 约束）' AS test_case;
START TRANSACTION;
INSERT INTO `inbound_order_detail` (`inbound_id`, `product_id`, `inbound_quantity`)
VALUES (1, 1, 0.00);
ROLLBACK;

SELECT '负向测试 7：出库明细数量为负数（预期 ERROR 3819 CHECK 约束）' AS test_case;
START TRANSACTION;
INSERT INTO `outbound_order_detail` (`outbound_id`, `product_id`, `outbound_quantity`)
VALUES (1, 1, -5.00);
ROLLBACK;

SELECT '负向测试 8：重复入库单号（预期 ERROR 1062）' AS test_case;
START TRANSACTION;
INSERT INTO `inbound_order` (`inbound_no`, `inbound_time`, `inbound_user_id`)
VALUES ('IN20261201001', '2026-12-22 08:00:00', 2);
ROLLBACK;

SELECT '负向测试 9：删除仍被商品引用的分类（预期 ERROR 1451 外键限制删除）' AS test_case;
START TRANSACTION;
DELETE FROM `product_category` WHERE `category_id` = 1;
ROLLBACK;

SELECT '负向测试 10：入库明细引用不存在的商品 999（预期 ERROR 1452 外键）' AS test_case;
START TRANSACTION;
INSERT INTO `inbound_order_detail` (`inbound_id`, `product_id`, `inbound_quantity`)
VALUES (1, 999, 5.00);
ROLLBACK;

SELECT '负向测试结束后数据核对：用户数/商品数/分类数应保持 3 / 13 / 4' AS summary;
SELECT (SELECT COUNT(*) FROM `sys_user`) AS user_count,
       (SELECT COUNT(*) FROM `product`) AS product_count,
       (SELECT COUNT(*) FROM `product_category`) AS category_count,
       (SELECT `stock_quantity` FROM `product` WHERE `product_code` = 'P001') AS p001_stock_should_be_25;
