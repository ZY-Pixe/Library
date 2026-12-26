-- ============================================================
--  图书座位预约系统 - 数据库初始化脚本
--
--  用法：
--    mysql -uroot -p < backend/src/main/resources/db/schema.sql
--
--  包含：建库 + 建表 + 种子数据（2 楼栋 / 5 楼层 / 8 区域 / 31 座位）
--  字符集：utf8mb4
-- ============================================================

-- 1. 建库（若已存在则跳过）
CREATE DATABASE IF NOT EXISTS `library_seat_booking`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `library_seat_booking`;

-- 2. 建表 + 种子数据
-- 全程关闭外键检查：表之间有级联外键，
-- mysqldump 的导出顺序（字母序）与外键依赖顺序不一致，
-- 建表和插入数据时都需要临时关闭检查。
SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS `area`;
CREATE TABLE `area` (
  `area_id` int unsigned NOT NULL AUTO_INCREMENT COMMENT '区域ID',
  `floor_id` int unsigned NOT NULL COMMENT '所属楼层ID',
  `area_code` varchar(10) NOT NULL COMMENT '区域编码，大写字母，如 A',
  `area_name` varchar(50) NOT NULL COMMENT '区域名称，如 自习区A',
  `area_type` tinyint NOT NULL DEFAULT '1' COMMENT '类型：1=自习区 2=阅览区 3=电子阅览区 4=研讨室',
  `plan_image` varchar(200) DEFAULT NULL COMMENT '区域平面图URL',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=开放 0=停用',
  `sort` int NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记：值为删除时间，未删除为 1970-01-01 00:00:00.000',
  PRIMARY KEY (`area_id`),
  UNIQUE KEY `uk_floor_area` (`floor_id`,`area_code`,`deleted`),
  CONSTRAINT `fk_area_floor` FOREIGN KEY (`floor_id`) REFERENCES `floor` (`floor_id`) ON DELETE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=23 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='区域表';
DROP TABLE IF EXISTS `building`;
CREATE TABLE `building` (
  `building_id` int unsigned NOT NULL AUTO_INCREMENT COMMENT '楼栋ID',
  `building_code` varchar(20) NOT NULL COMMENT '楼栋编码，单词+数字，如 building1',
  `building_name` varchar(50) NOT NULL COMMENT '楼栋名称，如 总馆',
  `address` varchar(200) DEFAULT NULL COMMENT '地址',
  `open_time` time DEFAULT '08:00:00' COMMENT '开放时间',
  `close_time` time DEFAULT '22:00:00' COMMENT '闭馆时间',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=开放 0=停用',
  `sort` int NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记：值为删除时间，未删除为 1970-01-01 00:00:00.000',
  PRIMARY KEY (`building_id`),
  UNIQUE KEY `uk_building_code` (`building_code`,`deleted`)
) ENGINE=InnoDB AUTO_INCREMENT=66 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='楼栋表';
DROP TABLE IF EXISTS `floor`;
CREATE TABLE `floor` (
  `floor_id` int unsigned NOT NULL AUTO_INCREMENT COMMENT '楼层ID',
  `building_id` int unsigned NOT NULL COMMENT '所属楼栋ID',
  `floor_code` varchar(20) NOT NULL COMMENT '楼层编码，单词+数字，如 floor1',
  `floor_name` varchar(50) NOT NULL COMMENT '楼层名称，如 二楼',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=开放 0=停用',
  `sort` int NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记：值为删除时间，未删除为 1970-01-01 00:00:00.000',
  PRIMARY KEY (`floor_id`),
  UNIQUE KEY `uk_building_floor` (`building_id`,`floor_code`,`deleted`),
  CONSTRAINT `fk_floor_building` FOREIGN KEY (`building_id`) REFERENCES `building` (`building_id`) ON DELETE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=20 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='楼层表';
DROP TABLE IF EXISTS `seat`;
CREATE TABLE `seat` (
  `seat_id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '座位ID',
  `area_id` int unsigned NOT NULL COMMENT '所属区域ID',
  `col_letter` char(1) NOT NULL COMMENT '列号，小写字母，如 a',
  `row_num` int NOT NULL COMMENT '行号，数字，从1开始',
  `seat_no` varchar(10) NOT NULL COMMENT '座位编号，小写字母+数字，如 a1',
  `seat_code` varchar(100) NOT NULL COMMENT '座位全局编码：楼栋/楼层/区域/座位号，如 building1/floor2/B/a1',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '基础状态：1=可用 2=维修 3=停用',
  `remark` varchar(200) DEFAULT NULL COMMENT '备注',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记：值为删除时间，未删除为 1970-01-01 00:00:00.000',
  PRIMARY KEY (`seat_id`),
  UNIQUE KEY `uk_seat_code` (`seat_code`,`deleted`),
  UNIQUE KEY `uk_area_position` (`area_id`,`col_letter`,`row_num`,`deleted`),
  UNIQUE KEY `uk_area_seat_no` (`area_id`,`seat_no`,`deleted`),
  KEY `idx_area` (`area_id`),
  KEY `idx_status` (`status`),
  CONSTRAINT `fk_seat_area` FOREIGN KEY (`area_id`) REFERENCES `area` (`area_id`) ON DELETE CASCADE
) ENGINE=InnoDB AUTO_INCREMENT=59 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='座位表';
-- 3. 种子数据
LOCK TABLES `area` WRITE;
INSERT INTO `area` (`area_id`, `floor_id`, `area_code`, `area_name`, `area_type`, `plan_image`, `status`, `sort`, `created_at`, `updated_at`, `deleted`) VALUES (1,1,'A','大厅自习区',1,NULL,1,1,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(2,1,'B','报刊阅览区',2,NULL,1,2,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(3,2,'A','电子阅览区',3,NULL,1,1,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(4,2,'B','自习区A',1,NULL,1,2,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(5,2,'C','自习区B',1,NULL,1,3,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(6,3,'A','研讨室',4,NULL,1,1,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(7,4,'A','综合阅览区',2,NULL,1,1,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(8,5,'A','自习区',1,NULL,1,1,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000');
UNLOCK TABLES;
LOCK TABLES `building` WRITE;
INSERT INTO `building` (`building_id`, `building_code`, `building_name`, `address`, `open_time`, `close_time`, `status`, `sort`, `created_at`, `updated_at`, `deleted`) VALUES (1,'building1','总馆','校园中心广场北侧','08:00:00','22:00:00',1,1,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(2,'building2','文科分馆','文科楼旁','08:30:00','21:30:00',1,2,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000');
UNLOCK TABLES;
LOCK TABLES `floor` WRITE;
INSERT INTO `floor` (`floor_id`, `building_id`, `floor_code`, `floor_name`, `status`, `sort`, `created_at`, `updated_at`, `deleted`) VALUES (1,1,'floor1','一楼',1,1,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(2,1,'floor2','二楼',1,2,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(3,1,'floor3','三楼',1,3,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(4,2,'floor1','一楼',1,1,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000'),(5,2,'floor2','二楼',1,2,'2026-12-14 15:56:29','2026-12-14 18:30:30','1970-01-01 00:00:00.000');
UNLOCK TABLES;
LOCK TABLES `seat` WRITE;
INSERT INTO `seat` (`seat_id`, `area_id`, `col_letter`, `row_num`, `seat_no`, `seat_code`, `status`, `remark`, `created_at`, `updated_at`, `deleted`) VALUES (1,1,'a',1,'a1','building1/floor1/A/a1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(2,1,'b',1,'b1','building1/floor1/A/b1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(3,1,'c',1,'c1','building1/floor1/A/c1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(4,1,'a',2,'a2','building1/floor1/A/a2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(5,1,'b',2,'b2','building1/floor1/A/b2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(6,1,'c',2,'c2','building1/floor1/A/c2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(7,3,'a',1,'a1','building1/floor2/A/a1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(8,3,'b',1,'b1','building1/floor2/A/b1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(9,3,'c',1,'c1','building1/floor2/A/c1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(10,3,'a',2,'a2','building1/floor2/A/a2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(11,3,'b',2,'b2','building1/floor2/A/b2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(12,3,'c',2,'c2','building1/floor2/A/c2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(13,4,'a',1,'a1','building1/floor2/B/a1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(14,4,'b',1,'b1','building1/floor2/B/b1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(15,4,'c',1,'c1','building1/floor2/B/c1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(16,4,'d',1,'d1','building1/floor2/B/d1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(17,4,'a',2,'a2','building1/floor2/B/a2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(18,4,'b',2,'b2','building1/floor2/B/b2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(19,4,'c',2,'c2','building1/floor2/B/c2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(20,4,'d',2,'d2','building1/floor2/B/d2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(21,4,'a',3,'a3','building1/floor2/B/a3',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(22,4,'b',3,'b3','building1/floor2/B/b3',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(23,4,'c',3,'c3','building1/floor2/B/c3',2,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(24,4,'d',3,'d3','building1/floor2/B/d3',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(25,7,'a',1,'a1','building2/floor1/A/a1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(26,7,'b',1,'b1','building2/floor1/A/b1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(27,7,'a',2,'a2','building2/floor1/A/a2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(28,7,'b',2,'b2','building2/floor1/A/b2',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(29,8,'a',1,'a1','building2/floor2/A/a1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(30,8,'b',1,'b1','building2/floor2/A/b1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000'),(31,8,'c',1,'c1','building2/floor2/A/c1',1,NULL,'2026-12-14 15:56:29','2026-12-14 15:56:29','1970-01-01 00:00:00.000');
UNLOCK TABLES;
-- 恢复外键检查
SET FOREIGN_KEY_CHECKS = 1;

-- ============================================================
--  幂等迁移：为已建库的环境删除 area / floor 的开放关闭时间列
--
--  需求：开放时间、闭馆时间只在楼栋维护。
--  楼层和区域原本各有一份「为空则继承上级」的字段，
--  但代码里并没有真正的继承计算，各存各的，容易出现
--  「楼栋改了、楼层没改」的时间不一致，统一收敛到楼栋。
--
--  幂等：先查 information_schema，已删则跳过。
-- ============================================================
SET @area_has_time = (
    SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'area' AND column_name = 'open_time'
);
SET @area_ddl = IF(
    @area_has_time > 0,
    'ALTER TABLE `area` DROP COLUMN `open_time`, DROP COLUMN `close_time`',
    'SELECT ''area.open_time already dropped'' AS message'
);
PREPARE area_stmt FROM @area_ddl;
EXECUTE area_stmt;
DEALLOCATE PREPARE area_stmt;

SET @floor_has_time = (
    SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'floor' AND column_name = 'open_time'
);
SET @floor_ddl = IF(
    @floor_has_time > 0,
    'ALTER TABLE `floor` DROP COLUMN `open_time`, DROP COLUMN `close_time`',
    'SELECT ''floor.open_time already dropped'' AS message'
);
PREPARE floor_stmt FROM @floor_ddl;
EXECUTE floor_stmt;
DEALLOCATE PREPARE floor_stmt;

-- ============================================================
--  完成。表结构说明：
--  building 楼栋表 / floor 楼层表 / area 区域表 / seat 座位表
--
--  所有表均为逻辑删除：deleted 字段存删除时间戳，
--  未删除 = '1970-01-01 00:00:00.000'，已删除 = 删除时刻。
--  唯一索引已包含 deleted，因此软删后可用相同编码重新创建。
-- ============================================================
