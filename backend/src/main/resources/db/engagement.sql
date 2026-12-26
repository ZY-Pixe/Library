USE `library_seat_booking`;

SET @checked_in_exists = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema=DATABASE() AND table_name='reservation' AND column_name='checked_in_at'
);
SET @migration_sql = IF(@checked_in_exists=0,
  'ALTER TABLE `reservation` ADD COLUMN `checked_in_at` datetime DEFAULT NULL',
  'SELECT 1');
PREPARE migration_stmt FROM @migration_sql;
EXECUTE migration_stmt;
DEALLOCATE PREPARE migration_stmt;

SET @violation_exists = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema=DATABASE() AND table_name='reservation' AND column_name='violation_processed'
);
SET @migration_sql = IF(@violation_exists=0,
  'ALTER TABLE `reservation` ADD COLUMN `violation_processed` tinyint NOT NULL DEFAULT 0',
  'SELECT 1');
PREPARE migration_stmt FROM @migration_sql;
EXECUTE migration_stmt;
DEALLOCATE PREPARE migration_stmt;

CREATE TABLE IF NOT EXISTS `user_reputation` (
  `user_id` bigint unsigned NOT NULL,
  `score` int NOT NULL DEFAULT 100,
  `blacklisted_until` datetime DEFAULT NULL,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`user_id`),
  CONSTRAINT `fk_reputation_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `user_notice` (
  `notice_id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `user_id` bigint unsigned NOT NULL,
  `type` varchar(30) NOT NULL,
  `title` varchar(200) NOT NULL,
  `content` varchar(1000) NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `read_at` datetime DEFAULT NULL,
  PRIMARY KEY (`notice_id`), KEY `idx_notice_user_read` (`user_id`,`read_at`,`notice_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `student_message` (
  `message_id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `sender_id` bigint unsigned NOT NULL,
  `recipient_role` varchar(30) NOT NULL,
  `category` varchar(30) NOT NULL,
  `subject` varchar(200) NOT NULL,
  `content` varchar(3000) NOT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'open',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `handled_by` bigint unsigned DEFAULT NULL,
  `reply` varchar(3000) DEFAULT NULL,
  `handled_at` datetime DEFAULT NULL,
  PRIMARY KEY (`message_id`), KEY `idx_message_category_status` (`category`,`status`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `announcement` (
  `announcement_id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `title` varchar(200) NOT NULL,
  `content` text NOT NULL,
  `publisher_id` bigint unsigned NOT NULL,
  `published_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `active` tinyint NOT NULL DEFAULT 1,
  PRIMARY KEY (`announcement_id`), KEY `idx_announcement_active` (`active`,`published_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
