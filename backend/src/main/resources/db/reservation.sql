-- ============================================================
--  图书座位预约系统 - 座位预约表
--
--  同一天一座、一人最多一条有效预约。历史记录以 NULL 释放唯一键。
--  旧时段仅用于展示，已建库请执行 booking-concurrency.sql。
-- ============================================================

USE `library_seat_booking`;

CREATE TABLE IF NOT EXISTS `reservation` (
  `reservation_id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '预约ID',
  `seat_id` bigint unsigned NOT NULL COMMENT '座位ID',
  `user_id` bigint unsigned NOT NULL COMMENT '预约人ID',
  `username` varchar(50) NOT NULL COMMENT '预约人用户名（冗余，便于查询展示）',
  `reserve_date` date NOT NULL COMMENT '预约日期',
  `period` varchar(20) NOT NULL COMMENT '预约范围：allday=全天，旧记录保留原时段',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=有效 2=已取消 3=已完成',
  `active_flag` tinyint DEFAULT '1' COMMENT '有效标记：1=占用中 NULL=不占用。用于唯一索引规避重复冲突',
  `remark` varchar(200) DEFAULT NULL COMMENT '备注',
  `cancelled_at` datetime DEFAULT NULL COMMENT '取消时间',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记',
  PRIMARY KEY (`reservation_id`),
  UNIQUE KEY `uk_seat_day_active` (`seat_id`,`reserve_date`,`active_flag`),
  UNIQUE KEY `uk_user_active` (`user_id`,`active_flag`),
  KEY `idx_user_date` (`user_id`,`reserve_date`),
  KEY `idx_date_period` (`reserve_date`,`period`),
  CONSTRAINT `fk_reservation_seat` FOREIGN KEY (`seat_id`) REFERENCES `seat` (`seat_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='座位预约表';

-- ------------------------------------------------------------
-- 幂等迁移：为已建库的环境补上 uk_user_active 唯一索引
-- （CREATE TABLE IF NOT EXISTS 不会给已存在的表加索引，故单独处理）
-- ------------------------------------------------------------
SET @uk_exists = (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'reservation'
      AND index_name = 'uk_user_active'
);
SET @uk_sql = IF(
    @uk_exists = 0,
    'ALTER TABLE `reservation` ADD UNIQUE KEY `uk_user_active` (`user_id`,`active_flag`)',
    'SELECT ''uk_user_active already exists'' AS message'
);
PREPARE uk_stmt FROM @uk_sql;
EXECUTE uk_stmt;
DEALLOCATE PREPARE uk_stmt;

