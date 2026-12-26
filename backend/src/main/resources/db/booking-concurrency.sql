-- 在 reservation.sql、operations.sql 后执行，可重复运行。
-- 如有同一座位同日的多笔有效预约，新增唯一键会失败，须人工核对，保留所有历史记录。
USE library_seat_booking;

SET @ddl = IF(EXISTS(
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema=DATABASE() AND table_name='reservation' AND index_name='uk_seat_day_active'
), 'SELECT 1', 'ALTER TABLE reservation ADD UNIQUE KEY uk_seat_day_active (seat_id,reserve_date,active_flag)');
PREPARE booking_stmt FROM @ddl;
EXECUTE booking_stmt;
DEALLOCATE PREPARE booking_stmt;

SET @ddl = IF(EXISTS(
    SELECT 1 FROM information_schema.columns
    WHERE table_schema=DATABASE() AND table_name='reservation_waitlist'
      AND column_name='created_at' AND datetime_precision < 6
), 'ALTER TABLE reservation_waitlist MODIFY created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)', 'SELECT 1');
PREPARE booking_stmt FROM @ddl;
EXECUTE booking_stmt;
DEALLOCATE PREPARE booking_stmt;

SET @ddl = IF(EXISTS(
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema=DATABASE() AND table_name='reservation_waitlist' AND index_name='idx_wait_day_queue'
), 'SELECT 1', 'ALTER TABLE reservation_waitlist ADD KEY idx_wait_day_queue (reserve_date,status,created_at,id)');
PREPARE booking_stmt FROM @ddl;
EXECUTE booking_stmt;
DEALLOCATE PREPARE booking_stmt;
