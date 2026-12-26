USE `library_seat_booking`;
SET @n=(SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='seat_repair' AND column_name='handled_by');
SET @s=IF(@n=0,'ALTER TABLE seat_repair ADD COLUMN handled_by bigint unsigned DEFAULT NULL','SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
SET @n=(SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='seat_repair' AND column_name='handled_at');
SET @s=IF(@n=0,'ALTER TABLE seat_repair ADD COLUMN handled_at datetime DEFAULT NULL','SELECT 1');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
CREATE TABLE IF NOT EXISTS work_event (
  id bigint unsigned AUTO_INCREMENT PRIMARY KEY, kind varchar(20) NOT NULL,
  item_id bigint unsigned NOT NULL, actor_id bigint unsigned NOT NULL,
  action varchar(30) NOT NULL, note varchar(3000) NOT NULL,
  created_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_work_item(kind,item_id,id), KEY idx_work_actor(actor_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS work_report (
  id bigint unsigned AUTO_INCREMENT PRIMARY KEY, kind varchar(20) NOT NULL,
  item_id bigint unsigned NOT NULL, librarian_id bigint unsigned NOT NULL,
  content varchar(3000) NOT NULL, response varchar(3000),
  responded_by bigint unsigned, responded_at datetime,
  created_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_report_librarian(librarian_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
