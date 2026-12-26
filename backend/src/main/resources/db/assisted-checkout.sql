USE `library_seat_booking`;

INSERT INTO permission(permission_code,permission_name,module,type,sort,status)
VALUES ('ops:assistedCheckout','为学生教师代签退','operations','api',119,1)
ON DUPLICATE KEY UPDATE permission_name=VALUES(permission_name),status=1;

INSERT IGNORE INTO role_permission(role_id,permission_id)
SELECT r.role_id,p.permission_id FROM role r CROSS JOIN permission p
WHERE r.role_code='librarian' AND r.status=1
  AND r.deleted='1970-01-01 00:00:00.000'
  AND p.permission_code='ops:assistedCheckout' AND p.deleted='1970-01-01 00:00:00.000';
