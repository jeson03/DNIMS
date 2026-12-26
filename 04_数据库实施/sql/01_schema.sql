-- ============================================================
-- 日用品库存管理系统（DNIMS）数据库结构脚本
-- 阶段：第四阶段 MySQL 数据库实施
-- 依据：《03_详细设计/01_详细设计.md》《08_原始资料与交接/项目上下文与交接说明.md》确定的 7 张核心表设计基线
-- 环境：MySQL 8.0（InnoDB，utf8mb4）
-- 说明：重复执行会重建 7 张业务表并清空原有数据，请仅在开发/实训环境执行
-- ============================================================

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `dnims`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE `dnims`;

-- 按外键依赖的反向顺序删除，保证脚本可重复执行
DROP TABLE IF EXISTS `outbound_order_detail`;
DROP TABLE IF EXISTS `outbound_order`;
DROP TABLE IF EXISTS `inbound_order_detail`;
DROP TABLE IF EXISTS `inbound_order`;
DROP TABLE IF EXISTS `product`;
DROP TABLE IF EXISTS `product_category`;
DROP TABLE IF EXISTS `sys_user`;

-- ------------------------------------------------------------
-- 1. 用户表 sys_user
-- ------------------------------------------------------------
CREATE TABLE `sys_user` (
  `user_id`       BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户编号',
  `username`      VARCHAR(50)  NOT NULL                COMMENT '登录用户名',
  `password_hash` VARCHAR(255) NOT NULL                COMMENT '密码哈希（不保存明文密码）',
  `real_name`     VARCHAR(50)  NOT NULL                COMMENT '姓名或显示名称',
  `role`          VARCHAR(20)  NOT NULL                COMMENT '角色：ADMIN/OPERATOR/VIEWER',
  `user_status`   TINYINT      NOT NULL DEFAULT 1      COMMENT '账号状态：1启用，0停用',
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `uk_username` (`username`),
  CONSTRAINT `chk_user_role` CHECK (`role` IN ('ADMIN', 'OPERATOR', 'VIEWER')),
  CONSTRAINT `chk_user_status` CHECK (`user_status` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统用户表';

-- ------------------------------------------------------------
-- 2. 商品分类表 product_category
-- ------------------------------------------------------------
CREATE TABLE `product_category` (
  `category_id`   BIGINT       NOT NULL AUTO_INCREMENT COMMENT '分类编号',
  `category_name` VARCHAR(50)  NOT NULL                COMMENT '分类名称',
  `category_desc` VARCHAR(255) DEFAULT NULL            COMMENT '分类说明',
  `created_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`category_id`),
  UNIQUE KEY `uk_category_name` (`category_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商品分类表';

-- ------------------------------------------------------------
-- 3. 商品表 product（含受控冗余字段 stock_quantity）
-- ------------------------------------------------------------
CREATE TABLE `product` (
  `product_id`     BIGINT        NOT NULL AUTO_INCREMENT COMMENT '商品编号',
  `product_code`   VARCHAR(40)   NOT NULL                COMMENT '商品编码',
  `product_name`   VARCHAR(100)  NOT NULL                COMMENT '商品名称',
  `category_id`    BIGINT        NOT NULL                COMMENT '所属分类编号',
  `specification`  VARCHAR(100)  DEFAULT NULL            COMMENT '规格型号',
  `unit`           VARCHAR(20)   NOT NULL                COMMENT '计量单位',
  `unit_price`     DECIMAL(10,2) NOT NULL DEFAULT 0.00   COMMENT '参考单价',
  `stock_quantity` DECIMAL(10,2) NOT NULL DEFAULT 0.00   COMMENT '当前库存数量（只允许出入库事务修改）',
  `safety_stock`   DECIMAL(10,2) NOT NULL DEFAULT 0.00   COMMENT '安全库存阈值',
  `product_status` TINYINT       NOT NULL DEFAULT 1      COMMENT '商品状态：1启用，0停用',
  `created_at`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`product_id`),
  UNIQUE KEY `uk_product_code` (`product_code`),
  KEY `idx_product_category` (`category_id`),
  KEY `idx_product_name` (`product_name`),
  CONSTRAINT `fk_product_category` FOREIGN KEY (`category_id`)
    REFERENCES `product_category` (`category_id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_product_unit_price` CHECK (`unit_price` >= 0),
  CONSTRAINT `chk_product_stock_qty` CHECK (`stock_quantity` >= 0),
  CONSTRAINT `chk_product_safety_stock` CHECK (`safety_stock` >= 0),
  CONSTRAINT `chk_product_status` CHECK (`product_status` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商品及当前库存表';

-- ------------------------------------------------------------
-- 4. 入库单表 inbound_order
-- ------------------------------------------------------------
CREATE TABLE `inbound_order` (
  `inbound_id`      BIGINT       NOT NULL AUTO_INCREMENT COMMENT '入库单编号',
  `inbound_no`      VARCHAR(40)  NOT NULL                COMMENT '入库单号',
  `inbound_time`    DATETIME     NOT NULL                COMMENT '实际入库时间',
  `inbound_user_id` BIGINT       NOT NULL                COMMENT '入库经办用户编号',
  `inbound_remark`  VARCHAR(255) DEFAULT NULL            COMMENT '入库备注',
  `created_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`inbound_id`),
  UNIQUE KEY `uk_inbound_no` (`inbound_no`),
  KEY `idx_inbound_time` (`inbound_time`),
  KEY `idx_inbound_user_time` (`inbound_user_id`, `inbound_time`),
  CONSTRAINT `fk_inbound_user` FOREIGN KEY (`inbound_user_id`)
    REFERENCES `sys_user` (`user_id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='入库单主表';

-- ------------------------------------------------------------
-- 5. 入库明细表 inbound_order_detail
-- ------------------------------------------------------------
CREATE TABLE `inbound_order_detail` (
  `inbound_detail_id` BIGINT        NOT NULL AUTO_INCREMENT COMMENT '入库明细编号',
  `inbound_id`        BIGINT        NOT NULL                COMMENT '所属入库单编号',
  `product_id`        BIGINT        NOT NULL                COMMENT '入库商品编号',
  `inbound_quantity`  DECIMAL(10,2) NOT NULL                COMMENT '入库数量（>0）',
  `unit_price`        DECIMAL(10,2) DEFAULT NULL            COMMENT '入库时参考单价（可选）',
  PRIMARY KEY (`inbound_detail_id`),
  KEY `idx_ind_order` (`inbound_id`),
  KEY `idx_ind_product` (`product_id`),
  CONSTRAINT `fk_inbound_detail_order` FOREIGN KEY (`inbound_id`)
    REFERENCES `inbound_order` (`inbound_id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_inbound_detail_product` FOREIGN KEY (`product_id`)
    REFERENCES `product` (`product_id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_inbound_detail_qty` CHECK (`inbound_quantity` > 0),
  CONSTRAINT `chk_inbound_detail_unit_price` CHECK (`unit_price` IS NULL OR `unit_price` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='入库单明细表';

-- ------------------------------------------------------------
-- 6. 出库单表 outbound_order
-- ------------------------------------------------------------
CREATE TABLE `outbound_order` (
  `outbound_id`      BIGINT       NOT NULL AUTO_INCREMENT COMMENT '出库单编号',
  `outbound_no`      VARCHAR(40)  NOT NULL                COMMENT '出库单号',
  `outbound_time`    DATETIME     NOT NULL                COMMENT '实际出库时间',
  `outbound_user_id` BIGINT       NOT NULL                COMMENT '出库经办用户编号',
  `outbound_remark`  VARCHAR(255) DEFAULT NULL            COMMENT '出库备注',
  `created_at`       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`outbound_id`),
  UNIQUE KEY `uk_outbound_no` (`outbound_no`),
  KEY `idx_outbound_time` (`outbound_time`),
  KEY `idx_outbound_user_time` (`outbound_user_id`, `outbound_time`),
  CONSTRAINT `fk_outbound_user` FOREIGN KEY (`outbound_user_id`)
    REFERENCES `sys_user` (`user_id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='出库单主表';

-- ------------------------------------------------------------
-- 7. 出库明细表 outbound_order_detail
-- ------------------------------------------------------------
CREATE TABLE `outbound_order_detail` (
  `outbound_detail_id` BIGINT        NOT NULL AUTO_INCREMENT COMMENT '出库明细编号',
  `outbound_id`        BIGINT        NOT NULL                COMMENT '所属出库单编号',
  `product_id`         BIGINT        NOT NULL                COMMENT '出库商品编号',
  `outbound_quantity`  DECIMAL(10,2) NOT NULL                COMMENT '出库数量（>0）',
  PRIMARY KEY (`outbound_detail_id`),
  KEY `idx_outd_order` (`outbound_id`),
  KEY `idx_outd_product` (`product_id`),
  CONSTRAINT `fk_outbound_detail_order` FOREIGN KEY (`outbound_id`)
    REFERENCES `outbound_order` (`outbound_id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_outbound_detail_product` FOREIGN KEY (`product_id`)
    REFERENCES `product` (`product_id`)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_outbound_detail_qty` CHECK (`outbound_quantity` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='出库单明细表';
