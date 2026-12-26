USE `library_seat_booking`;

INSERT INTO permission(permission_code,permission_name,module,type,sort,status) VALUES
('engagement:messages','处理学生教师留言','engagement','api',100,1),
('engagement:publish','发布和管理公告','engagement','api',101,1),
('ops:repairs','处理维修申报','operations','api',110,1),
('ops:appeals','审核违约申诉','operations','api',111,1),
('ops:qr','管理座位二维码','operations','api',112,1),
('ops:reports','查看运营报表','operations','api',113,1),
('ops:reputation','调整信誉分','operations','api',114,1),
('ops:rules','配置预约规则','operations','api',115,1),
('ops:calendar','配置开放日历','operations','api',116,1),
('ops:audit','查看操作审计','operations','api',117,1),
('ops:assistedCheckin','为学生教师代签到','operations','api',118,1),
('ops:assistedCheckout','为学生教师代签退','operations','api',119,1)
ON DUPLICATE KEY UPDATE permission_name=VALUES(permission_name),module=VALUES(module),status=1;

-- 收回图书管理员对空间结构和系统配置的写权限。
DELETE rp FROM role_permission rp
JOIN role r ON r.role_id=rp.role_id
JOIN permission p ON p.permission_id=rp.permission_id
WHERE r.role_code='librarian' AND r.deleted='1970-01-01 00:00:00.000'
  AND (p.permission_code IN ('building:add','building:edit','building:delete',
    'floor:add','floor:edit','floor:delete','area:add','area:edit','area:delete',
    'seat:add','seat:edit','seat:delete','ops:reputation','ops:rules','ops:calendar',
    'ops:audit','role:assignPermission','*:*:*'));

INSERT IGNORE INTO role_permission(role_id,permission_id)
SELECT r.role_id,p.permission_id FROM role r CROSS JOIN permission p
WHERE r.deleted='1970-01-01 00:00:00.000' AND p.deleted='1970-01-01 00:00:00.000'
  AND ((r.role_code='librarian' AND p.permission_code IN
      ('engagement:messages','engagement:publish','ops:repairs','ops:appeals','ops:qr','ops:reports','ops:assistedCheckin','ops:assistedCheckout'))
    OR r.role_code='super_admin');
