-- ============================================================
--  图书座位预约系统 - 用户 / 角色 / 权限（RBAC 五张表）+ 用户操作日志表
--
--  经典 RBAC 模型，用户与权限不直接关联，全部通过角色中转：
--    user ──< user_role >── role ──< role_permission >── permission
--
--  1. user             用户表（只存账号与状态，不含角色字段）
--  2. role             角色表
--  3. permission       权限表（菜单 / 按钮 / 接口权限码）
--  4. user_role        用户-角色关联表（多对多）
--  5. role_permission  角色-权限关联表（多对多）
--  附：user_operation_log 用户操作日志表（id / 操作时间 / 具体操作，只增不改）
--
--  登录时按 user_id 联表查出 role_code 列表与 permission_code 列表，
--  一并写入 JWT 和 LoginVO；后端用 @RequirePermission 校验权限码，
--  前端用 roles 过滤菜单、用 permissions 控制按钮显隐。
--
--  密码采用 BCrypt 哈希存储，不可逆。
--
--  四种身份（角色）：
--    teacher     教师       —— 可查看空间、预约座位
--    student     学生       —— 与教师权限相同
--    librarian   图书管理员 —— 兼具教师/学生的预约权限，另可管理空间与预约，
--                              并只读查询用户信息（不含增删改）；一个用户只能有一个角色
--    super_admin 超级管理员 —— 拥有全部权限，含用户增删改查
--
--  初始账号：admin / admin123456（超级管理员），user / user123456（学生），
--            teacher / admin123456（教师），librarian / admin123456（图书管理员）
--  系统新建 / Excel 导入 / 重置的初始密码统一为 a12345678（见 UserServiceImpl.DEFAULT_PASSWORD）
--
--  脚本幂等，可重复执行；旧库中的 admin / user 角色会自动迁移到新角色。
-- ============================================================

USE `library_seat_booking`;

-- 关闭外键检查，保证任意顺序建表 / 插种子数据都不报 1452 / 3730
SET FOREIGN_KEY_CHECKS = 0;

-- ------------------------------------------------------------
-- 1. 用户表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `user` (
  `user_id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  `username` varchar(50) NOT NULL COMMENT '登录用户名',
  `password` varchar(100) NOT NULL COMMENT '密码哈希（BCrypt）',
  `nickname` varchar(50) NOT NULL COMMENT '昵称',
  `college` varchar(100) DEFAULT NULL COMMENT '学院',
  `major` varchar(100) DEFAULT NULL COMMENT '专业',
  `class_name` varchar(100) DEFAULT NULL COMMENT '班级',
  `avatar` varchar(500) DEFAULT NULL COMMENT '头像地址',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=启用 0=禁用',
  `last_login_at` datetime DEFAULT NULL COMMENT '最后登录时间',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记',
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `uk_username` (`username`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户表';

-- 兼容旧版本：早期 user 表用 role varchar 存角色，RBAC 改造后角色改由
-- user_role 关联，这里幂等地删掉遗留列（列不存在时执行 SELECT 1 空操作）
SET @drop_role_sql = (
  SELECT IF(COUNT(*) > 0, 'ALTER TABLE `user` DROP COLUMN `role`', 'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'user'
    AND COLUMN_NAME = 'role'
);
PREPARE drop_role_stmt FROM @drop_role_sql;
EXECUTE drop_role_stmt;
DEALLOCATE PREPARE drop_role_stmt;

-- 兼容旧版本：幂等补齐学院 / 专业 / 班级三列（列已存在时执行 SELECT 1 空操作）
SET @add_college_sql = (
  SELECT IF(COUNT(*) > 0, 'SELECT 1',
            'ALTER TABLE `user` ADD COLUMN `college` varchar(100) DEFAULT NULL COMMENT ''学院'' AFTER `nickname`')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'college'
);
PREPARE add_college_stmt FROM @add_college_sql;
EXECUTE add_college_stmt;
DEALLOCATE PREPARE add_college_stmt;

SET @add_major_sql = (
  SELECT IF(COUNT(*) > 0, 'SELECT 1',
            'ALTER TABLE `user` ADD COLUMN `major` varchar(100) DEFAULT NULL COMMENT ''专业'' AFTER `college`')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'major'
);
PREPARE add_major_stmt FROM @add_major_sql;
EXECUTE add_major_stmt;
DEALLOCATE PREPARE add_major_stmt;

SET @add_class_sql = (
  SELECT IF(COUNT(*) > 0, 'SELECT 1',
            'ALTER TABLE `user` ADD COLUMN `class_name` varchar(100) DEFAULT NULL COMMENT ''班级'' AFTER `major`')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'class_name'
);
PREPARE add_class_stmt FROM @add_class_sql;
EXECUTE add_class_stmt;
DEALLOCATE PREPARE add_class_stmt;

-- ------------------------------------------------------------
-- 1.5 学院 / 专业 / 班级 字典表（三级级联）
--     用户表只存名称字符串，归属关系由这三张表保证；
--     新增 / 编辑用户时三字段必填，且校验专业属于学院、班级属于专业。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `college` (
  `college_id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '学院ID',
  `college_name` varchar(100) NOT NULL COMMENT '学院名称',
  `sort` int NOT NULL DEFAULT '0' COMMENT '显示顺序',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=启用 0=禁用',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记',
  PRIMARY KEY (`college_id`),
  UNIQUE KEY `uk_college_name` (`college_name`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学院字典表';

CREATE TABLE IF NOT EXISTS `major` (
  `major_id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '专业ID',
  `college_id` bigint unsigned NOT NULL COMMENT '所属学院ID',
  `major_name` varchar(100) NOT NULL COMMENT '专业名称',
  `sort` int NOT NULL DEFAULT '0' COMMENT '显示顺序',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=启用 0=禁用',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记',
  PRIMARY KEY (`major_id`),
  UNIQUE KEY `uk_college_major` (`college_id`,`major_name`,`deleted`),
  CONSTRAINT `fk_major_college` FOREIGN KEY (`college_id`) REFERENCES `college` (`college_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='专业字典表';

CREATE TABLE IF NOT EXISTS `class_info` (
  `class_id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '班级ID',
  `major_id` bigint unsigned NOT NULL COMMENT '所属专业ID',
  `class_name` varchar(100) NOT NULL COMMENT '班级名称',
  `sort` int NOT NULL DEFAULT '0' COMMENT '显示顺序',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=启用 0=禁用',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记',
  PRIMARY KEY (`class_id`),
  UNIQUE KEY `uk_major_class` (`major_id`,`class_name`,`deleted`),
  CONSTRAINT `fk_class_major` FOREIGN KEY (`major_id`) REFERENCES `major` (`major_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='班级字典表';

-- 种子数据：学院
INSERT INTO `college` (`college_name`, `sort`) VALUES
('计算机学院', 1), ('文学院', 2), ('理学院', 3)
ON DUPLICATE KEY UPDATE `college_name` = `college_name`;

-- 种子数据：专业（学院 -> 专业）
INSERT INTO `major` (`college_id`, `major_name`, `sort`)
SELECT c.`college_id`, m.`major_name`, m.`sort`
FROM `college` c
JOIN (
  SELECT '计算机学院' AS college_name, '软件工程' AS major_name, 1 AS sort
  UNION ALL SELECT '计算机学院', '计算机科学与技术', 2
  UNION ALL SELECT '文学院', '汉语言文学', 1
  UNION ALL SELECT '理学院', '数学与应用数学', 1
) m ON c.`college_name` = m.`college_name`
WHERE NOT EXISTS (
  SELECT 1 FROM `major` x
  WHERE x.`college_id` = c.`college_id` AND x.`major_name` = m.`major_name`
    AND x.`deleted` = '1970-01-01 00:00:00.000'
);

-- 种子数据：班级（专业 -> 班级）
INSERT INTO `class_info` (`major_id`, `class_name`, `sort`)
SELECT mj.`major_id`, cl.`class_name`, cl.`sort`
FROM `major` mj
JOIN `college` c ON c.`college_id` = mj.`college_id`
JOIN (
  SELECT '计算机学院' AS college_name, '软件工程' AS major_name, '软工2201' AS class_name, 1 AS sort
  UNION ALL SELECT '计算机学院', '软件工程', '软工2202', 2
  UNION ALL SELECT '计算机学院', '计算机科学与技术', '计科2201', 1
  UNION ALL SELECT '文学院', '汉语言文学', '中文2201', 1
  UNION ALL SELECT '理学院', '数学与应用数学', '数学2201', 1
) cl ON c.`college_name` = cl.`college_name` AND mj.`major_name` = cl.`major_name`
WHERE NOT EXISTS (
  SELECT 1 FROM `class_info` x
  WHERE x.`major_id` = mj.`major_id` AND x.`class_name` = cl.`class_name`
    AND x.`deleted` = '1970-01-01 00:00:00.000'
);

-- ------------------------------------------------------------
-- 2. 角色表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `role` (
  `role_id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '角色ID',
  `role_code` varchar(50) NOT NULL COMMENT '角色编码：teacher / student / librarian / super_admin',
  `role_name` varchar(50) NOT NULL COMMENT '角色名称',
  `description` varchar(200) DEFAULT NULL COMMENT '角色说明',
  `sort` int NOT NULL DEFAULT '0' COMMENT '显示顺序',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=启用 0=禁用',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记',
  PRIMARY KEY (`role_id`),
  UNIQUE KEY `uk_role_code` (`role_code`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色表';

-- ------------------------------------------------------------
-- 3. 权限表
--    type: menu=菜单  button=按钮  api=接口
--    permission_code 与后端 @RequirePermission 的值一一对应
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `permission` (
  `permission_id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '权限ID',
  `permission_code` varchar(100) NOT NULL COMMENT '权限码，如 building:add',
  `permission_name` varchar(50) NOT NULL COMMENT '权限名称',
  `module` varchar(50) NOT NULL COMMENT '所属模块，如 building / reservation',
  `type` varchar(20) NOT NULL DEFAULT 'api' COMMENT '类型：menu=菜单 button=按钮 api=接口',
  `parent_id` bigint unsigned NOT NULL DEFAULT '0' COMMENT '父权限ID，0=顶级',
  `sort` int NOT NULL DEFAULT '0' COMMENT '显示顺序',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1=启用 0=禁用',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记',
  PRIMARY KEY (`permission_id`),
  UNIQUE KEY `uk_permission_code` (`permission_code`,`deleted`),
  KEY `idx_module` (`module`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='权限表';

-- ------------------------------------------------------------
-- 4. 用户-角色关联表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `user_role` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` bigint unsigned NOT NULL COMMENT '用户ID',
  `role_id` bigint unsigned NOT NULL COMMENT '角色ID',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_id`,`role_id`,`deleted`),
  KEY `idx_role` (`role_id`),
  CONSTRAINT `fk_ur_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`user_id`) ON DELETE CASCADE,
  CONSTRAINT `fk_ur_role` FOREIGN KEY (`role_id`) REFERENCES `role` (`role_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户角色关联表';

-- ------------------------------------------------------------
-- 5. 角色-权限关联表
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `role_permission` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `role_id` bigint unsigned NOT NULL COMMENT '角色ID',
  `permission_id` bigint unsigned NOT NULL COMMENT '权限ID',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` datetime(3) NOT NULL DEFAULT '1970-01-01 00:00:00.000' COMMENT '逻辑删除标记',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_permission` (`role_id`,`permission_id`,`deleted`),
  KEY `idx_permission` (`permission_id`),
  CONSTRAINT `fk_rp_role` FOREIGN KEY (`role_id`) REFERENCES `role` (`role_id`) ON DELETE CASCADE,
  CONSTRAINT `fk_rp_permission` FOREIGN KEY (`permission_id`) REFERENCES `permission` (`permission_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色权限关联表';

-- ============================================================
--  种子数据：用户
-- ============================================================
INSERT INTO `user` (`username`, `password`, `nickname`, `college`, `major`, `class_name`, `avatar`, `status`)
VALUES
('admin',     '$2a$10$kDh/Zxk/1sXF7knipchV7e5tfb0/bpCrSEZlN1SlRuZBFgp15EN9O', '超级管理员', '计算机学院', '软件工程', '软工2201', 'https://avatars.githubusercontent.com/u/44761321', 1),
('user',      '$2a$10$.BPc3wwxsv5r5ktcAhiAauuTKH9bouFXHEDv6SPglJS4RV/cZ5TE6', '学生',       '计算机学院', '软件工程', '软工2201', 'https://avatars.githubusercontent.com/u/52823142', 1),
('teacher',   '$2a$10$kDh/Zxk/1sXF7knipchV7e5tfb0/bpCrSEZlN1SlRuZBFgp15EN9O', '教师',       '计算机学院', '软件工程', '软工2201', 'https://avatars.githubusercontent.com/u/44761321', 1),
('librarian', '$2a$10$kDh/Zxk/1sXF7knipchV7e5tfb0/bpCrSEZlN1SlRuZBFgp15EN9O', '图书管理员', '计算机学院', '软件工程', '软工2201', 'https://avatars.githubusercontent.com/u/52823142', 1)
ON DUPLICATE KEY UPDATE
  `password` = VALUES(`password`),
  `nickname` = VALUES(`nickname`),
  `status` = VALUES(`status`);

-- 幂等：给历史遗留的学院/专业/班级空值补一个合法默认归属（仅填空，不覆盖已填值）
UPDATE `user`
SET `college` = '计算机学院', `major` = '软件工程', `class_name` = '软工2201'
WHERE `college` IS NULL OR `college` = ''
   OR `major` IS NULL OR `major` = ''
   OR `class_name` IS NULL OR `class_name` = '';

-- ============================================================
--  种子数据：角色
-- ============================================================
INSERT INTO `role` (`role_code`, `role_name`, `description`, `sort`, `status`)
VALUES
('teacher',     '教师',       '教师，可查看空间并预约座位', 1, 1),
('student',     '学生',       '学生，与教师权限相同，可预约座位', 2, 1),
('librarian',   '图书管理员', '兼具教师/学生权限，可管理空间与预约，可只读查询用户', 3, 1),
('super_admin', '超级管理员', '拥有全部权限，含用户增删改查与角色授权', 4, 1)
ON DUPLICATE KEY UPDATE
  `role_name` = VALUES(`role_name`),
  `description` = VALUES(`description`),
  `sort` = VALUES(`sort`),
  `status` = VALUES(`status`);

-- ============================================================
--  种子数据：权限码
--    命名规范 <模块>:<动作>，与后端 @RequirePermission 一致
--    *:*:* 为超级通配，命中后跳过所有权限校验
-- ============================================================
INSERT INTO `permission` (`permission_code`, `permission_name`, `module`, `type`, `sort`, `status`)
VALUES
('*:*:*',                 '全部权限',       'system',      'api',    0, 1),

-- 首页统计
('statistics:view',       '查看统计看板',   'statistics',  'menu',   10, 1),

-- 空间管理：菜单 + 增删改查
('building:view',         '楼栋管理',       'building',    'menu',   20, 1),
('building:list',         '查询楼栋',       'building',    'api',    21, 1),
('building:add',          '新增楼栋',       'building',    'button', 22, 1),
('building:edit',         '修改楼栋',       'building',    'button', 23, 1),
('building:delete',       '删除楼栋',       'building',    'button', 24, 1),

('floor:view',            '楼层管理',       'floor',       'menu',   30, 1),
('floor:list',            '查询楼层',       'floor',       'api',    31, 1),
('floor:add',             '新增楼层',       'floor',       'button', 32, 1),
('floor:edit',            '修改楼层',       'floor',       'button', 33, 1),
('floor:delete',          '删除楼层',       'floor',       'button', 34, 1),

('area:view',             '区域管理',       'area',        'menu',   40, 1),
('area:list',             '查询区域',       'area',        'api',    41, 1),
('area:add',              '新增区域',       'area',        'button', 42, 1),
('area:edit',             '修改区域',       'area',        'button', 43, 1),
('area:delete',           '删除区域',       'area',        'button', 44, 1),

('seat:view',             '座位管理',       'seat',        'menu',   50, 1),
('seat:list',             '查询座位',       'seat',        'api',    51, 1),
('seat:add',              '新增座位',       'seat',        'button', 52, 1),
('seat:edit',             '修改座位',       'seat',        'button', 53, 1),
('seat:delete',           '删除座位',       'seat',        'button', 54, 1),

-- 座位预约
('reservation:view',      '座位预约',       'reservation', 'menu',   60, 1),
('reservation:list',      '查询我的预约',   'reservation', 'api',    61, 1),
('reservation:create',    '创建预约',       'reservation', 'button', 62, 1),
('reservation:cancel',    '取消预约',       'reservation', 'button', 63, 1),
('reservation:cancelAny', '取消任意预约',   'reservation', 'button', 64, 1),
('reservation:listAll',   '查看全部预约',   'reservation', 'button', 65, 1),
('seatmap:view',          '座位图',         'reservation', 'menu',   66, 1),

-- 用户管理
('user:view',             '用户管理',       'user',        'menu',   70, 1),
('user:list',             '查询用户',       'user',        'api',    71, 1),
('user:add',              '新增用户',       'user',        'button', 72, 1),
('user:edit',             '修改用户',       'user',        'button', 73, 1),
('user:delete',           '删除用户',       'user',        'button', 74, 1),
('user:batchDelete',      '批量删除用户',   'user',        'button', 75, 1),
('user:import',           'Excel 导入用户', 'user',        'button', 76, 1),
('user:resetPwd',         '重置密码',       'user',        'button', 77, 1),
('user:assignRole',       '分配角色',       'user',        'button', 78, 1),

-- 角色管理
('role:view',             '角色管理',       'role',        'menu',   80, 1),
('role:list',             '查询角色',       'role',        'api',    81, 1),
('role:assignPermission', '分配权限',       'role',        'button', 82, 1)
ON DUPLICATE KEY UPDATE
  `permission_name` = VALUES(`permission_name`),
  `module` = VALUES(`module`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `status` = VALUES(`status`);

-- ============================================================
--  种子数据：用户-角色
-- ============================================================
INSERT INTO `user_role` (`user_id`, `role_id`)
SELECT u.`user_id`, r.`role_id`
FROM `user` u
JOIN `role` r
JOIN (
  SELECT 'admin' AS username, 'super_admin' AS role_code
  UNION ALL SELECT 'user', 'student'
  UNION ALL SELECT 'teacher', 'teacher'
  UNION ALL SELECT 'librarian', 'librarian'
) m ON u.`username` = m.username AND r.`role_code` = m.role_code
WHERE NOT EXISTS (
  SELECT 1 FROM `user_role` ur
  WHERE ur.`user_id` = u.`user_id` AND ur.`role_id` = r.`role_id`
    AND ur.`deleted` = '1970-01-01 00:00:00.000'
);

-- ============================================================
--  种子数据：角色-权限
--
--  教师 / 学生 / 图书管理员共有的「查看 + 预约」权限
-- ============================================================
INSERT INTO `role_permission` (`role_id`, `permission_id`)
SELECT r.`role_id`, p.`permission_id`
FROM `role` r JOIN `permission` p
WHERE r.`role_code` IN ('teacher', 'student', 'librarian')
  AND p.`permission_code` IN (
    'statistics:view',
    'building:view', 'building:list',
    'floor:view', 'floor:list',
    'area:view', 'area:list',
    'seat:view', 'seat:list',
    'reservation:view', 'reservation:list', 'reservation:create',
    'reservation:cancel', 'seatmap:view'
  )
  AND NOT EXISTS (
    SELECT 1 FROM `role_permission` rp
    WHERE rp.`role_id` = r.`role_id` AND rp.`permission_id` = p.`permission_id`
      AND rp.`deleted` = '1970-01-01 00:00:00.000'
  );

-- 图书管理员额外拥有：查看/取消任意预约 + 只读查询用户
-- 只给 user:view / user:list，不含 user:add / edit / delete / batchDelete /
-- import / resetPwd / assignRole 与 role:*，用户增删改与角色授权只归超级管理员
INSERT INTO `role_permission` (`role_id`, `permission_id`)
SELECT r.`role_id`, p.`permission_id`
FROM `role` r JOIN `permission` p
WHERE r.`role_code` = 'librarian'
  AND p.`permission_code` IN (
    'reservation:cancelAny', 'reservation:listAll',
    'user:view', 'user:list'
  )
  AND NOT EXISTS (
    SELECT 1 FROM `role_permission` rp
    WHERE rp.`role_id` = r.`role_id` AND rp.`permission_id` = p.`permission_id`
      AND rp.`deleted` = '1970-01-01 00:00:00.000'
  );

-- 超级管理员拥有全部权限码（含 *:*:* 通配与用户管理）
INSERT INTO `role_permission` (`role_id`, `permission_id`)
SELECT r.`role_id`, p.`permission_id`
FROM `role` r JOIN `permission` p
WHERE r.`role_code` = 'super_admin'
  AND NOT EXISTS (
    SELECT 1 FROM `role_permission` rp
    WHERE rp.`role_id` = r.`role_id` AND rp.`permission_id` = p.`permission_id`
      AND rp.`deleted` = '1970-01-01 00:00:00.000'
  );

-- ============================================================
--  旧库迁移：admin → super_admin，user → student
--  先补新关联，再逻辑删旧关联与旧角色，保证重复执行不产生孤儿关联
-- ============================================================
INSERT IGNORE INTO `user_role` (`user_id`, `role_id`)
SELECT ur.`user_id`, nr.`role_id`
FROM `user_role` ur
JOIN `role` old ON old.`role_id` = ur.`role_id`
JOIN `role` nr ON nr.`deleted` = '1970-01-01 00:00:00.000'
WHERE ur.`deleted` = '1970-01-01 00:00:00.000'
  AND ((old.`role_code` = 'admin' AND nr.`role_code` = 'super_admin')
    OR (old.`role_code` = 'user'  AND nr.`role_code` = 'student'));

UPDATE `user_role` ur
JOIN `role` old ON old.`role_id` = ur.`role_id`
SET ur.`deleted` = NOW(3)
WHERE ur.`deleted` = '1970-01-01 00:00:00.000'
  AND old.`role_code` IN ('admin', 'user');

UPDATE `role_permission` rp
JOIN `role` old ON old.`role_id` = rp.`role_id`
SET rp.`deleted` = NOW(3)
WHERE rp.`deleted` = '1970-01-01 00:00:00.000'
  AND old.`role_code` IN ('admin', 'user');

UPDATE `role`
SET `deleted` = NOW(3)
WHERE `deleted` = '1970-01-01 00:00:00.000'
  AND `role_code` IN ('admin', 'user');

SET FOREIGN_KEY_CHECKS = 1;

-- ------------------------------------------------------------
-- 6. 用户操作日志表（只有三个字段：id、操作时间、具体操作）
--    用户的新增 / 修改 / 删除，无论成功失败都留痕；
--    日志由独立事务写入，不随业务事务回滚。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `user_operation_log` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '日志ID',
  `operate_time` datetime(3) NOT NULL COMMENT '操作时间',
  `operation` varchar(1000) NOT NULL COMMENT '具体操作：操作人 + 动作 + 对象 + 结果（失败含原因）',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户操作日志（只增不改）';

-- ============================================================
--  验收查询（可选）：查看每个用户的角色与权限
--  SELECT u.username, r.role_code, p.permission_code
--  FROM `user` u
--  JOIN `user_role` ur ON ur.user_id = u.user_id
--  JOIN `role` r ON r.role_id = ur.role_id
--  JOIN `role_permission` rp ON rp.role_id = r.role_id
--  JOIN `permission` p ON p.permission_id = rp.permission_id
--  WHERE u.deleted = '1970-01-01 00:00:00.000'
--    AND ur.deleted = '1970-01-01 00:00:00.000'
--    AND r.deleted = '1970-01-01 00:00:00.000'
--    AND rp.deleted = '1970-01-01 00:00:00.000'
--    AND p.deleted = '1970-01-01 00:00:00.000'
--  ORDER BY u.user_id, p.sort;
-- ============================================================
