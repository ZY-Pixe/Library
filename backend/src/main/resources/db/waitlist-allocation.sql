USE `library_seat_booking`;

SET @has_seat = (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='reservation_waitlist' AND column_name='assigned_seat_id');
SET @sql = IF(@has_seat=0,'ALTER TABLE reservation_waitlist ADD COLUMN assigned_seat_id bigint unsigned DEFAULT NULL','SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_res = (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='reservation_waitlist' AND column_name='reservation_id');
SET @sql = IF(@has_res=0,'ALTER TABLE reservation_waitlist ADD COLUMN reservation_id bigint unsigned DEFAULT NULL','SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
