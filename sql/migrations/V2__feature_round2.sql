-- =============================================================
-- V2 增量升级脚本（在 V1 初始化脚本之上的增量变更，可重复执行）
-- 内容：密码策略字段 + 字典/参数/公告表 + 新菜单权限点 + 默认配置数据
-- =============================================================
USE `permission_admin`;
SET NAMES utf8mb4;

-- 1) 用户表：密码更新时间 + 首次登录强制改密标记
SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'sys_user' AND column_name = 'pwd_update_time') = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `pwd_update_time` DATETIME NULL DEFAULT NULL AFTER `password`',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'sys_user' AND column_name = 'need_change_pwd') = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `need_change_pwd` TINYINT NOT NULL DEFAULT 0 AFTER `pwd_update_time`',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) 字典类型表
CREATE TABLE IF NOT EXISTS `sys_dict_type` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '字典ID',
  `dict_name`    VARCHAR(64)     NOT NULL                COMMENT '字典名称',
  `dict_type`    VARCHAR(64)     NOT NULL                COMMENT '字典类型编码',
  `status`       TINYINT         NOT NULL DEFAULT 0      COMMENT '状态：0 正常，1 停用',
  `remark`       VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '备注',
  `create_by`    VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '创建人',
  `create_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`    VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '更新人',
  `update_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 正常，1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dict_type` (`dict_type`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='字典类型表';

-- 3) 字典数据表
CREATE TABLE IF NOT EXISTS `sys_dict_data` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '字典数据ID',
  `dict_type`    VARCHAR(64)     NOT NULL                COMMENT '字典类型编码',
  `dict_label`   VARCHAR(64)     NOT NULL                COMMENT '显示标签',
  `dict_value`   VARCHAR(64)     NOT NULL                COMMENT '存储值',
  `sort`         INT             NOT NULL DEFAULT 0      COMMENT '排序（升序）',
  `status`       TINYINT         NOT NULL DEFAULT 0      COMMENT '状态：0 正常，1 停用',
  `remark`       VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '备注',
  `create_by`    VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '创建人',
  `create_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`    VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '更新人',
  `update_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 正常，1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_dict_type` (`dict_type`),
  UNIQUE KEY `uk_dict_data` (`dict_type`, `dict_value`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='字典数据表';

-- 4) 参数配置表
CREATE TABLE IF NOT EXISTS `sys_config` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '参数ID',
  `config_name`  VARCHAR(64)     NOT NULL                COMMENT '参数名称',
  `config_key`   VARCHAR(64)     NOT NULL                COMMENT '参数键名',
  `config_value` VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '参数键值',
  `config_type`  TINYINT         NOT NULL DEFAULT 0      COMMENT '是否内置：0 否，1 是（内置参数不允许删除）',
  `remark`       VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '备注',
  `create_by`    VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '创建人',
  `create_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`    VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '更新人',
  `update_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 正常，1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_config_key` (`config_key`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='参数配置表';

-- 5) 通知公告表
CREATE TABLE IF NOT EXISTS `sys_notice` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '公告ID',
  `title`        VARCHAR(100)    NOT NULL                COMMENT '公告标题',
  `content`      TEXT            NULL                    COMMENT '公告内容',
  `notice_type`  TINYINT         NOT NULL DEFAULT 1      COMMENT '公告类型：1 通知，2 公告',
  `status`       TINYINT         NOT NULL DEFAULT 0      COMMENT '状态：0 正常（发布），1 关闭',
  `create_by`    VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '创建人',
  `create_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`    VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '更新人',
  `update_time`  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`      TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 正常，1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_notice_status` (`status`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='通知公告表';

-- 6) 公告已读记录表
CREATE TABLE IF NOT EXISTS `sys_notice_read` (
  `notice_id`    BIGINT UNSIGNED NOT NULL COMMENT '公告ID',
  `user_id`      BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  `read_time`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '阅读时间',
  PRIMARY KEY (`notice_id`, `user_id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='公告已读记录表';

-- 7) 新菜单权限点（按 id 幂等写入）
INSERT IGNORE INTO `sys_menu` (`id`, `parent_id`, `menu_name`, `menu_type`, `path`, `component`, `perms`, `icon`, `sort`) VALUES
-- 系统管理目录下新增菜单
(6,  1,   '字典管理', 'C', 'dict',   'system/dict/index',      'system:dict:list',      'collection', 5),
(7,  1,   '参数配置', 'C', 'config', 'system/config/index',    'system:config:list',    'edit',       6),
(8,  1,   '通知公告', 'C', 'notice', 'system/notice/index',    'system:notice:list',    'bell',       7),
(9,  1,   '在线用户', 'C', 'online', 'system/online/index',    'monitor:online:list',   'monitor',    8),
(10, 1,   '登录日志', 'C', 'login-log', 'system/loginlog/index', 'system:loginlog:list', 'document',   9),
-- 用户管理：解锁按钮
(107, 2,  '账号解锁', 'F', NULL, NULL, 'system:user:unlock', NULL, 7),
-- 字典管理按钮
(501, 6,  '字典查询', 'F', NULL, NULL, 'system:dict:query',  NULL, 1),
(502, 6,  '字典新增', 'F', NULL, NULL, 'system:dict:add',    NULL, 2),
(503, 6,  '字典修改', 'F', NULL, NULL, 'system:dict:edit',   NULL, 3),
(504, 6,  '字典删除', 'F', NULL, NULL, 'system:dict:remove', NULL, 4),
-- 参数配置按钮
(601, 7,  '参数查询', 'F', NULL, NULL, 'system:config:query',  NULL, 1),
(602, 7,  '参数新增', 'F', NULL, NULL, 'system:config:add',    NULL, 2),
(603, 7,  '参数修改', 'F', NULL, NULL, 'system:config:edit',   NULL, 3),
(604, 7,  '参数删除', 'F', NULL, NULL, 'system:config:remove', NULL, 4),
-- 通知公告按钮
(701, 8,  '公告查询', 'F', NULL, NULL, 'system:notice:query',  NULL, 1),
(702, 8,  '公告新增', 'F', NULL, NULL, 'system:notice:add',    NULL, 2),
(703, 8,  '公告修改', 'F', NULL, NULL, 'system:notice:edit',   NULL, 3),
(704, 8,  '公告删除', 'F', NULL, NULL, 'system:notice:remove', NULL, 4),
-- 在线用户：强退按钮

-- 登录日志：删除按钮（独立权限点，与操作日志分开授权）
(901, 10, '登录日志删除', 'F', NULL, NULL, 'system:loginlog:remove', NULL, 1),
(801, 9,  '强制下线', 'F', NULL, NULL, 'monitor:online:forceLogout', NULL, 1);

-- 8) 内置参数配置（按 config_key 幂等）
INSERT IGNORE INTO `sys_config` (`config_name`, `config_key`, `config_value`, `config_type`, `remark`, `create_by`) VALUES
('日志保留天数', 'sys.log.retentionDays', '90', 1, '操作日志/登录日志超过该天数自动清理，0 表示不清理', 'system'),
('登录失败锁定次数', 'sys.login.maxFailCount', '5', 1, '连续登录失败达到该次数后锁定账号', 'system'),
('登录失败锁定时长(分钟)', 'sys.login.lockMinutes', '10', 1, '账号被锁定的时长（分钟）', 'system'),
('登录限流阈值', 'sys.rate.limit.login', '20', 1, '同一IP每分钟允许的登录请求次数，0 表示不限流', 'system'),
('验证码限流阈值', 'sys.rate.limit.captcha', '60', 1, '同一IP每分钟允许获取验证码的次数，0 表示不限流', 'system'),
('密码最大长度', 'sys.password.maxLength', '64', 1, '新密码最大长度', 'system');

-- 9) 默认字典（按 dict_type + dict_label 幂等）
INSERT IGNORE INTO `sys_dict_type` (`dict_name`, `dict_type`, `status`, `remark`, `create_by`) VALUES
('用户性别', 'sys_user_sex', 0, '性别字典', 'system'),
('公告类型', 'sys_notice_type', 0, '公告类型', 'system'),
('通用状态', 'sys_common_status', 0, '启停状态', 'system');

INSERT IGNORE INTO `sys_dict_data` (`dict_type`, `dict_label`, `dict_value`, `sort`, `status`, `remark`, `create_by`) VALUES
('sys_user_sex', '男', '1', 1, 0, '', 'system'),
('sys_user_sex', '女', '2', 2, 0, '', 'system'),
('sys_user_sex', '未知', '0', 3, 0, '', 'system'),
('sys_notice_type', '通知', '1', 1, 0, '', 'system'),
('sys_notice_type', '公告', '2', 2, 0, '', 'system'),
('sys_common_status', '正常', '0', 1, 0, '', 'system'),
('sys_common_status', '停用', '1', 2, 0, '', 'system');

-- 10) 超级管理员角色授予新增菜单
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`) SELECT 1, `id` FROM `sys_menu` WHERE `deleted` = 0;

-- 11) 初始登录公告
INSERT IGNORE INTO `sys_notice` (`id`, `title`, `content`, `notice_type`, `status`, `create_by`) VALUES
(1, '系统上线公告', '权限管理后台已上线，请首次登录后尽快修改初始密码。', 2, 0, 'admin');
