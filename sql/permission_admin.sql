-- =============================================================
-- 权限管理后台 · 数据库初始化脚本
-- 适配 MySQL 8.0 / utf8mb4，可重复执行（先 DROP 再 CREATE）
-- 说明：RBAC 五张核心表 + 操作日志表 + 初始化数据
-- 初始账号：admin / Admin@123（上线前务必修改）
-- =============================================================

CREATE DATABASE IF NOT EXISTS `permission_admin`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `permission_admin`;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- --------------------------------------------------
-- 1. 用户表
-- --------------------------------------------------
DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  `username`    VARCHAR(32)     NOT NULL                COMMENT '登录名（全局唯一，删除后不释放）',
  `password`    VARCHAR(100)    NOT NULL                COMMENT '密码（BCrypt 哈希）',
  `pwd_update_time` DATETIME     NULL DEFAULT NULL      COMMENT '密码最后修改时间',
  `need_change_pwd` TINYINT      NOT NULL DEFAULT 0     COMMENT '首次登录需强制改密：0 否，1 是',
  `nickname`    VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '昵称',
  `email`       VARCHAR(64)     NOT NULL DEFAULT ''     COMMENT '邮箱',
  `phone`       VARCHAR(20)     NOT NULL DEFAULT ''     COMMENT '手机号',
  `avatar`      VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '头像地址',
  `status`      TINYINT         NOT NULL DEFAULT 0      COMMENT '状态：0 正常，1 停用',
  `remark`      VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '备注',
  `create_by`   VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '创建人',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`   VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '更新人',
  `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 正常，1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  KEY `idx_status_deleted` (`status`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- --------------------------------------------------
-- 2. 角色表
-- --------------------------------------------------
DROP TABLE IF EXISTS `sys_role`;
CREATE TABLE `sys_role` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '角色ID',
  `role_name`   VARCHAR(32)     NOT NULL                COMMENT '角色名称',
  `role_key`    VARCHAR(64)     NOT NULL                COMMENT '角色标识（如 admin / common）',
  `sort`        INT             NOT NULL DEFAULT 0      COMMENT '排序（升序）',
  `status`      TINYINT         NOT NULL DEFAULT 0      COMMENT '状态：0 正常，1 停用',
  `remark`      VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '备注',
  `create_by`   VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '创建人',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`   VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '更新人',
  `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 正常，1 已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_key` (`role_key`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色表';

-- --------------------------------------------------
-- 3. 菜单/权限表（目录 M、菜单 C、按钮 F 统一存这张表）
-- --------------------------------------------------
DROP TABLE IF EXISTS `sys_menu`;
CREATE TABLE `sys_menu` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '菜单ID',
  `parent_id`   BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '父菜单ID，0 表示根节点',
  `menu_name`   VARCHAR(32)     NOT NULL                COMMENT '菜单名称',
  `menu_type`   CHAR(1)         NOT NULL                COMMENT '类型：M 目录，C 菜单，F 按钮',
  `path`        VARCHAR(128)    NULL                    COMMENT '路由地址（M/C 必填）',
  `component`   VARCHAR(128)    NULL                    COMMENT '前端组件路径（C 必填）',
  `perms`       VARCHAR(100)    NULL                    COMMENT '权限标识（如 system:user:add）',
  `icon`        VARCHAR(64)     NULL                    COMMENT '图标名',
  `sort`        INT             NOT NULL DEFAULT 0      COMMENT '同级排序（升序）',
  `visible`     TINYINT         NOT NULL DEFAULT 0      COMMENT '是否显示：0 显示，1 隐藏',
  `status`      TINYINT         NOT NULL DEFAULT 0      COMMENT '状态：0 正常，1 停用',
  `create_by`   VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '创建人',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`   VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '更新人',
  `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 正常，1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_parent_id` (`parent_id`),
  KEY `idx_perms` (`perms`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单权限表';

-- --------------------------------------------------
-- 4. 用户-角色关联表
-- --------------------------------------------------
DROP TABLE IF EXISTS `sys_user_role`;
CREATE TABLE `sys_user_role` (
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  `role_id`     BIGINT UNSIGNED NOT NULL COMMENT '角色ID',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`user_id`, `role_id`),
  KEY `idx_role_id` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色关联表';

-- --------------------------------------------------
-- 5. 角色-菜单关联表
-- --------------------------------------------------
DROP TABLE IF EXISTS `sys_role_menu`;
CREATE TABLE `sys_role_menu` (
  `role_id`     BIGINT UNSIGNED NOT NULL COMMENT '角色ID',
  `menu_id`     BIGINT UNSIGNED NOT NULL COMMENT '菜单ID',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`role_id`, `menu_id`),
  KEY `idx_menu_id` (`menu_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色菜单关联表';

-- --------------------------------------------------
-- 6. 登录日志表（独立于操作日志，登录成功/失败均记录）
-- --------------------------------------------------
DROP TABLE IF EXISTS `sys_login_log`;
CREATE TABLE `sys_login_log` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '登录日志ID',
  `username`       VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '登录账号',
  `ipaddr`         VARCHAR(64)     NOT NULL DEFAULT ''     COMMENT '登录IP',
  `login_location` VARCHAR(64)     NOT NULL DEFAULT ''     COMMENT '登录地点',
  `browser`        VARCHAR(64)     NOT NULL DEFAULT ''     COMMENT '浏览器',
  `os`             VARCHAR(64)     NOT NULL DEFAULT ''     COMMENT '操作系统',
  `status`         TINYINT         NOT NULL DEFAULT 0      COMMENT '状态：0 成功，1 失败',
  `msg`            VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '提示消息',
  `login_time`     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登录时间',
  PRIMARY KEY (`id`),
  KEY `idx_login_time` (`login_time`),
  KEY `idx_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='登录日志表';

-- --------------------------------------------------
-- 7. 操作日志表（@OperLog 切面异步写入）
-- --------------------------------------------------
DROP TABLE IF EXISTS `sys_oper_log`;
CREATE TABLE `sys_oper_log` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志ID',
  `title`          VARCHAR(64)     NOT NULL DEFAULT ''     COMMENT '模块标题（如 用户管理）',
  `business_type`  TINYINT         NOT NULL DEFAULT 0      COMMENT '业务类型：0 其他，1 新增，2 修改，3 删除，4 授权，5 导出',
  `method`         VARCHAR(200)    NOT NULL DEFAULT ''     COMMENT '方法全名',
  `request_method` VARCHAR(10)     NOT NULL DEFAULT ''     COMMENT 'HTTP 方法',
  `request_url`    VARCHAR(255)    NOT NULL DEFAULT ''     COMMENT '请求地址',
  `oper_id`        BIGINT UNSIGNED NULL                    COMMENT '操作人ID',
  `oper_name`      VARCHAR(32)     NOT NULL DEFAULT ''     COMMENT '操作人账号',
  `oper_ip`        VARCHAR(64)     NOT NULL DEFAULT ''     COMMENT '操作IP',
  `oper_param`     TEXT            NULL                    COMMENT '请求参数（脱敏后）',
  `json_result`    TEXT            NULL                    COMMENT '返回结果（截断）',
  `status`         TINYINT         NOT NULL DEFAULT 0      COMMENT '状态：0 成功，1 失败',
  `error_msg`      VARCHAR(2000)   NULL                    COMMENT '错误信息',
  `oper_time`      DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  `cost_time`      BIGINT          NOT NULL DEFAULT 0      COMMENT '耗时（毫秒）',
  PRIMARY KEY (`id`),
  KEY `idx_oper_time` (`oper_time`),
  KEY `idx_business_type` (`business_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志表';

SET FOREIGN_KEY_CHECKS = 1;

-- =============================================================
-- 初始化数据
-- =============================================================

-- 1) 用户：admin / Admin@123
INSERT INTO `sys_user` (`id`, `username`, `password`, `nickname`, `email`, `status`, `remark`, `create_by`) VALUES
(1, 'admin', '$2b$10$K8AFGNujS5QRFfUc7HMOtezAAorTQxrcMIirtmS6ZFyj.s1VKVIMi', '超级管理员', 'admin@example.com', 0, '系统内置超级管理员', 'system');

-- 2) 角色
INSERT INTO `sys_role` (`id`, `role_name`, `role_key`, `sort`, `status`, `remark`, `create_by`) VALUES
(1, '超级管理员', 'admin',  1, 0, '拥有全部权限', 'system'),
(2, '普通角色',   'common', 2, 0, '仅查看权限，用于演示', 'system');

-- 3) 菜单与权限点
INSERT INTO `sys_menu` (`id`, `parent_id`, `menu_name`, `menu_type`, `path`, `component`, `perms`, `icon`, `sort`) VALUES
-- 目录
(1,   0,   '系统管理', 'M', 'system', NULL,                    NULL,                  'setting',    1),
-- 菜单
(2,   1,   '用户管理', 'C', 'user',   'system/user/index',     'system:user:list',    'user',       1),
(3,   1,   '角色管理', 'C', 'role',   'system/role/index',     'system:role:list',    'peoples',    2),
(4,   1,   '菜单管理', 'C', 'menu',   'system/menu/index',     'system:menu:list',    'tree-table', 3),
(5,   1,   '日志管理', 'C', 'log',    'system/log/index',      'system:log:list',     'log',        4),
-- 用户管理按钮
(101, 2,   '用户查询', 'F', NULL, NULL, 'system:user:query',      NULL, 1),
(102, 2,   '用户新增', 'F', NULL, NULL, 'system:user:add',        NULL, 2),
(103, 2,   '用户修改', 'F', NULL, NULL, 'system:user:edit',       NULL, 3),
(104, 2,   '用户删除', 'F', NULL, NULL, 'system:user:remove',     NULL, 4),
(105, 2,   '重置密码', 'F', NULL, NULL, 'system:user:resetPwd',   NULL, 5),
(106, 2,   '分配角色', 'F', NULL, NULL, 'system:user:assignRole', NULL, 6),
-- 角色管理按钮
(201, 3,   '角色查询', 'F', NULL, NULL, 'system:role:query',  NULL, 1),
(202, 3,   '角色新增', 'F', NULL, NULL, 'system:role:add',    NULL, 2),
(203, 3,   '角色修改', 'F', NULL, NULL, 'system:role:edit',   NULL, 3),
(204, 3,   '角色删除', 'F', NULL, NULL, 'system:role:remove', NULL, 4),
(205, 3,   '分配权限', 'F', NULL, NULL, 'system:role:assign', NULL, 5),
-- 菜单管理按钮
(301, 4,   '菜单查询', 'F', NULL, NULL, 'system:menu:query',  NULL, 1),
(302, 4,   '菜单新增', 'F', NULL, NULL, 'system:menu:add',    NULL, 2),
(303, 4,   '菜单修改', 'F', NULL, NULL, 'system:menu:edit',   NULL, 3),
(304, 4,   '菜单删除', 'F', NULL, NULL, 'system:menu:remove', NULL, 4),
-- 日志管理按钮
(401, 5,   '日志删除', 'F', NULL, NULL, 'system:log:remove',  NULL, 1);

-- 4) 用户-角色：admin 绑定超级管理员
INSERT INTO `sys_user_role` (`user_id`, `role_id`) VALUES (1, 1);

-- 5) 角色-菜单：超级管理员拥有全部菜单；普通角色仅查看
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 1, `id` FROM `sys_menu` WHERE `deleted` = 0;

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`) VALUES
(2, 1), (2, 2), (2, 101), (2, 3), (2, 201), (2, 4), (2, 301), (2, 5);
