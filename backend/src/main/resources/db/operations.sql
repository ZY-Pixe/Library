USE `library_seat_booking`;

CREATE TABLE IF NOT EXISTS operation_setting (
  id int PRIMARY KEY, checkin_minutes int NOT NULL DEFAULT 15,
  penalty int NOT NULL DEFAULT 10, blacklist_threshold int NOT NULL DEFAULT 20,
  blacklist_days int NOT NULL DEFAULT 7, leave_minutes int NOT NULL DEFAULT 30
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT IGNORE INTO operation_setting(id) VALUES(1);
CREATE TABLE IF NOT EXISTS reservation_reminder (
  reservation_id bigint unsigned NOT NULL, stage int NOT NULL,
  PRIMARY KEY(reservation_id,stage)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS seat_qr (
  seat_id bigint unsigned PRIMARY KEY, token varchar(64) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS reservation_leave (
  reservation_id bigint unsigned PRIMARY KEY, until_at datetime NOT NULL,
  returned_at datetime DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS reservation_waitlist (
  id bigint unsigned AUTO_INCREMENT PRIMARY KEY, user_id bigint unsigned NOT NULL,
  seat_id bigint unsigned NOT NULL, reserve_date date NOT NULL, period varchar(20) NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'waiting', created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  assigned_seat_id bigint unsigned DEFAULT NULL, reservation_id bigint unsigned DEFAULT NULL,
  UNIQUE KEY uk_wait (user_id,seat_id,reserve_date,period), KEY idx_wait (status,seat_id,reserve_date,period),
  KEY idx_wait_day_queue (reserve_date,status,created_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS violation_appeal (
  id bigint unsigned AUTO_INCREMENT PRIMARY KEY, user_id bigint unsigned NOT NULL,
  reservation_id bigint unsigned NOT NULL, reason varchar(2000) NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'open', decision varchar(2000),
  handled_by bigint unsigned, created_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_appeal (reservation_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS seat_repair (
  id bigint unsigned AUTO_INCREMENT PRIMARY KEY, user_id bigint unsigned NOT NULL,
  seat_id bigint unsigned NOT NULL, description varchar(2000) NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'open', resolution varchar(2000),
  created_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
SET @repair_column_exists = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema=DATABASE() AND table_name='seat_repair' AND column_name='reservation_id'
);
SET @repair_column_sql = IF(@repair_column_exists=0,
  'ALTER TABLE seat_repair ADD COLUMN reservation_id bigint unsigned DEFAULT NULL',
  'SELECT 1');
PREPARE repair_column_stmt FROM @repair_column_sql;
EXECUTE repair_column_stmt;
DEALLOCATE PREPARE repair_column_stmt;
CREATE TABLE IF NOT EXISTS opening_exception (
  building_id bigint unsigned NOT NULL, open_date date NOT NULL, closed tinyint NOT NULL,
  open_time time, close_time time, reason varchar(200), PRIMARY KEY(building_id,open_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS operation_audit (
  id bigint unsigned AUTO_INCREMENT PRIMARY KEY, actor_id bigint unsigned NOT NULL,
  action varchar(80) NOT NULL, detail varchar(1000) NOT NULL,
  created_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
