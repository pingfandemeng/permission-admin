-- =============================================================
-- V6 工作流二期：组织架构、协作审批、字段权限、临时授权、异常中心
-- 可重复执行
-- =============================================================
USE `permission_admin`;
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `wf_add_column`;
DELIMITER $$
CREATE PROCEDURE `wf_add_column`(IN p_table VARCHAR(64), IN p_column VARCHAR(64), IN p_ddl TEXT)
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND COLUMN_NAME = p_column
  ) THEN
    SET @sql = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN ', p_ddl);
    PREPARE stmt FROM @sql;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END$$
DELIMITER ;

-- ---------- 组织 ----------
CREATE TABLE IF NOT EXISTS `sys_dept` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '部门ID',
  `parent_id`   BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '父部门，0 为根',
  `dept_name`   VARCHAR(64)     NOT NULL COMMENT '部门名称',
  `dept_code`   VARCHAR(64)     NOT NULL COMMENT '部门编码',
  `sort`        INT             NOT NULL DEFAULT 0 COMMENT '排序',
  `status`      TINYINT         NOT NULL DEFAULT 0 COMMENT '0 正常，1 停用',
  `remark`      VARCHAR(255)    NOT NULL DEFAULT '' COMMENT '备注',
  `create_by`   VARCHAR(32)     NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`   VARCHAR(32)     NOT NULL DEFAULT '' COMMENT '更新人',
  `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dept_code` (`dept_code`, `deleted`),
  KEY `idx_parent_sort` (`parent_id`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门表';

CREATE TABLE IF NOT EXISTS `sys_post` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '岗位ID',
  `post_name`   VARCHAR(64)     NOT NULL COMMENT '岗位名称',
  `post_code`   VARCHAR(64)     NOT NULL COMMENT '岗位编码',
  `sort`        INT             NOT NULL DEFAULT 0 COMMENT '排序',
  `status`      TINYINT         NOT NULL DEFAULT 0 COMMENT '0 正常，1 停用',
  `remark`      VARCHAR(255)    NOT NULL DEFAULT '' COMMENT '备注',
  `create_by`   VARCHAR(32)     NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_by`   VARCHAR(32)     NOT NULL DEFAULT '' COMMENT '更新人',
  `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_post_code` (`post_code`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='岗位表';

CREATE TABLE IF NOT EXISTS `sys_user_dept` (
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  `dept_id`     BIGINT UNSIGNED NOT NULL COMMENT '部门ID',
  `is_primary`  TINYINT         NOT NULL DEFAULT 0 COMMENT '1 主部门',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`user_id`, `dept_id`),
  KEY `idx_dept` (`dept_id`),
  KEY `idx_user_primary` (`user_id`, `is_primary`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户部门关系';

CREATE TABLE IF NOT EXISTS `sys_user_post` (
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '用户ID',
  `dept_id`     BIGINT UNSIGNED NOT NULL COMMENT '任职部门ID',
  `post_id`     BIGINT UNSIGNED NOT NULL COMMENT '岗位ID',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`user_id`, `dept_id`, `post_id`),
  KEY `idx_dept_post` (`dept_id`, `post_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户岗位关系';

CREATE TABLE IF NOT EXISTS `sys_dept_leader` (
  `dept_id`     BIGINT UNSIGNED NOT NULL COMMENT '部门ID',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '负责人用户ID',
  `sort`        INT             NOT NULL DEFAULT 0 COMMENT '排序',
  `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`dept_id`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门负责人';

-- ---------- 工作流增量 ----------
CALL wf_add_column('wf_instance', 'form_revision', '`form_revision` INT NOT NULL DEFAULT 0 COMMENT ''表单修订号'' AFTER `form_data`');
CALL wf_add_column('wf_task', 'sign_group_id', '`sign_group_id` BIGINT UNSIGNED NULL COMMENT ''加签组ID'' AFTER `delegate_id`');
CALL wf_add_column('wf_task', 'remind_before_time', '`remind_before_time` DATETIME NULL COMMENT ''提前提醒时间'' AFTER `due_time`');
CALL wf_add_column('wf_task', 'remind_stage', '`remind_stage` TINYINT NOT NULL DEFAULT 0 COMMENT ''已提醒阶段'' AFTER `remind_before_time`');
CALL wf_add_column('wf_cc', 'form_revision', '`form_revision` INT NOT NULL DEFAULT 0 COMMENT ''抄送时表单修订'' AFTER `cc_type`');
CALL wf_add_column('wf_task_history', 'form_revision', '`form_revision` INT NULL COMMENT ''操作时表单修订'' AFTER `form_snapshot`');

CREATE TABLE IF NOT EXISTS `wf_form_revision` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '修订ID',
  `instance_id`   BIGINT UNSIGNED NOT NULL COMMENT '实例ID',
  `revision_no`   INT             NOT NULL COMMENT '修订号',
  `node_run_id`   VARCHAR(64)     NULL COMMENT '节点批次',
  `submitter_id`  BIGINT UNSIGNED NOT NULL COMMENT '提交人',
  `form_data`     JSON            NOT NULL COMMENT '表单快照',
  `changed_keys`  JSON            NULL COMMENT '变更字段',
  `create_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_instance_rev` (`instance_id`, `revision_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='流程表单修订';

CREATE TABLE IF NOT EXISTS `wf_action_request` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '请求ID',
  `instance_id`   BIGINT UNSIGNED NOT NULL COMMENT '实例ID',
  `operator_id`   BIGINT UNSIGNED NOT NULL COMMENT '操作人',
  `request_id`    VARCHAR(64)     NOT NULL COMMENT '幂等号',
  `action_type`   VARCHAR(32)     NOT NULL COMMENT '动作',
  `payload_hash`  VARCHAR(64)     NOT NULL COMMENT '请求摘要',
  `result_json`   JSON            NULL COMMENT '结果',
  `create_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_action_req` (`instance_id`, `operator_id`, `request_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批动作幂等';

CREATE TABLE IF NOT EXISTS `wf_incident` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '异常ID',
  `instance_id`   BIGINT UNSIGNED NOT NULL COMMENT '实例ID',
  `task_id`       BIGINT UNSIGNED NULL COMMENT '任务ID',
  `event_id`      BIGINT UNSIGNED NULL COMMENT '事件ID',
  `incident_type` VARCHAR(64)     NOT NULL COMMENT '异常类型',
  `title`         VARCHAR(200)    NOT NULL COMMENT '标题',
  `detail`        VARCHAR(2000)   NULL COMMENT '脱敏详情',
  `node_id`       VARCHAR(64)     NULL COMMENT '失败节点',
  `status`        TINYINT         NOT NULL DEFAULT 0 COMMENT '0 待处理 1 处理中 2 已关闭',
  `owner_id`      BIGINT UNSIGNED NULL COMMENT '处理人',
  `owner_name`    VARCHAR(32)     NULL COMMENT '处理人名称',
  `handle_note`   VARCHAR(500)    NULL COMMENT '处理说明',
  `lock_version`  INT             NOT NULL DEFAULT 0 COMMENT '乐观锁',
  `create_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_status_time` (`status`, `create_time`),
  KEY `idx_instance` (`instance_id`),
  KEY `idx_type` (`incident_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='流程异常';

CREATE TABLE IF NOT EXISTS `wf_delegation` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '委托ID',
  `from_user_id`  BIGINT UNSIGNED NOT NULL COMMENT '委托人',
  `from_user_name` VARCHAR(32)    NOT NULL COMMENT '委托人名称',
  `to_user_id`    BIGINT UNSIGNED NOT NULL COMMENT '受托人',
  `to_user_name`  VARCHAR(32)     NOT NULL COMMENT '受托人名称',
  `process_key`   VARCHAR(64)     NULL COMMENT '流程标识，空表示全部',
  `start_time`    DATETIME        NOT NULL COMMENT '生效时间',
  `end_time`      DATETIME        NOT NULL COMMENT '结束时间',
  `status`        TINYINT         NOT NULL DEFAULT 1 COMMENT '1 生效 2 撤销 3 到期',
  `remark`        VARCHAR(255)    NOT NULL DEFAULT '' COMMENT '备注',
  `create_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_from_status` (`from_user_id`, `status`, `end_time`),
  KEY `idx_to_status` (`to_user_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批委托';

CREATE TABLE IF NOT EXISTS `wf_sign_group` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '加签组ID',
  `instance_id`   BIGINT UNSIGNED NOT NULL COMMENT '实例ID',
  `node_run_id`   VARCHAR(64)     NOT NULL COMMENT '节点批次',
  `parent_task_id` BIGINT UNSIGNED NOT NULL COMMENT '主任务ID',
  `sign_type`     VARCHAR(16)     NOT NULL COMMENT 'before / after',
  `status`        TINYINT         NOT NULL DEFAULT 0 COMMENT '0 进行中 1 通过 2 拒绝 3 取消',
  `create_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_run` (`node_run_id`, `status`),
  KEY `idx_parent` (`parent_task_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='加签组';

-- 存量临时授权：仅由临时流程写入且没有永久流程授权的关联，从永久集合移除
DELETE ur FROM `sys_user_role` ur
INNER JOIN `wf_role_grant` g ON g.user_id = ur.user_id AND g.role_id = ur.role_id
WHERE g.grant_type = 2 AND g.already_owned = 0
  AND NOT EXISTS (
    SELECT 1 FROM `wf_role_grant` p
    WHERE p.user_id = ur.user_id AND p.role_id = ur.role_id AND p.grant_type = 1 AND p.status = 1
  );

-- ---------- 种子组织 ----------
INSERT IGNORE INTO `sys_dept` (`id`, `parent_id`, `dept_name`, `dept_code`, `sort`, `status`, `create_by`) VALUES
(1, 0, '总部', 'HQ', 1, 0, 'system'),
(2, 1, '研发部', 'RD', 1, 0, 'system'),
(3, 1, '财务部', 'FIN', 2, 0, 'system');

INSERT IGNORE INTO `sys_post` (`id`, `post_name`, `post_code`, `sort`, `status`, `create_by`) VALUES
(1, '部门负责人', 'DEPT_LEADER', 1, 0, 'system'),
(2, '资产管理员', 'ASSET_ADMIN', 2, 0, 'system');

INSERT IGNORE INTO `sys_user_dept` (`user_id`, `dept_id`, `is_primary`) VALUES (1, 1, 1);
INSERT IGNORE INTO `sys_dept_leader` (`dept_id`, `user_id`, `sort`) VALUES (1, 1, 1), (2, 1, 1), (3, 1, 1);
INSERT IGNORE INTO `sys_user_post` (`user_id`, `dept_id`, `post_id`) VALUES (1, 1, 1), (1, 1, 2);

-- ---------- 菜单 ----------
INSERT IGNORE INTO `sys_menu` (`id`, `parent_id`, `menu_name`, `menu_type`, `path`, `component`, `perms`, `icon`, `sort`) VALUES
(11, 1, '组织架构', 'C', 'dept', 'system/dept/index', 'system:dept:list', 'tree', 10),
(12, 1, '岗位管理', 'C', 'post', 'system/post/index', 'system:post:list', 'post', 11),
(26, 20, '我的委托', 'C', 'delegation', 'workflow/delegation/index', 'workflow:delegation:manage', 'share', 6),
(27, 20, '待修改申请', 'C', 'returned', 'workflow/returned/index', 'workflow:instance:mine', 'edit', 7),
(35, 30, '异常中心', 'C', 'incident', 'workflow/incident/index', 'workflow:incident:list', 'warning', 5),
(36, 30, '授权记录', 'C', 'grant', 'workflow/grant/index', 'workflow:grant:list', 'lock', 6),
(1101, 11, '部门查询', 'F', NULL, NULL, 'system:dept:query', NULL, 1),
(1102, 11, '部门新增', 'F', NULL, NULL, 'system:dept:add', NULL, 2),
(1103, 11, '部门修改', 'F', NULL, NULL, 'system:dept:edit', NULL, 3),
(1104, 11, '部门删除', 'F', NULL, NULL, 'system:dept:remove', NULL, 4),
(1201, 12, '岗位查询', 'F', NULL, NULL, 'system:post:query', NULL, 1),
(1202, 12, '岗位新增', 'F', NULL, NULL, 'system:post:add', NULL, 2),
(1203, 12, '岗位修改', 'F', NULL, NULL, 'system:post:edit', NULL, 3),
(1204, 12, '岗位删除', 'F', NULL, NULL, 'system:post:remove', NULL, 4),
(2203, 22, '退回审批', 'F', NULL, NULL, 'workflow:task:return', NULL, 3),
(2204, 22, '转办审批', 'F', NULL, NULL, 'workflow:task:transfer', NULL, 4),
(2205, 22, '加签审批', 'F', NULL, NULL, 'workflow:task:addSign', NULL, 5),
(2402, 24, '重新提交', 'F', NULL, NULL, 'workflow:instance:resubmit', NULL, 2),
(2403, 24, '催办', 'F', NULL, NULL, 'workflow:instance:urge', NULL, 3),
(3501, 35, '异常处理', 'F', NULL, NULL, 'workflow:incident:handle', NULL, 1),
(3601, 36, '授权回收', 'F', NULL, NULL, 'workflow:grant:revoke', NULL, 1);

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT 1, `id` FROM `sys_menu` WHERE `id` IN (
  11,12,26,27,35,36,1101,1102,1103,1104,1201,1202,1203,1204,2203,2204,2205,2402,2403,3501,3601
);

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`) VALUES
(2, 20), (2, 26), (2, 27), (2, 2203), (2, 2204), (2, 2205), (2, 2402), (2, 2403);

-- 设备领用动态表单与流程（草稿，管理员可发布）
INSERT IGNORE INTO `wf_form` (`id`, `form_name`, `form_key`, `form_type`, `form_schema`, `form_options`, `business_type`, `description`, `status`, `create_by`) VALUES
(2, '设备领用', 'equipment_apply', 1,
 '{"schemaVersion":2,"fields":[{"fieldKey":"deviceType","label":"设备类型","type":"select","required":true,"span":12,"options":[{"label":"笔记本","value":"laptop"},{"label":"显示器","value":"monitor"},{"label":"其他","value":"other"}]},{"fieldKey":"quantity","label":"申请数量","type":"number","required":true,"span":12,"conditionEnabled":true},{"fieldKey":"purpose","label":"用途","type":"textarea","required":true,"span":24},{"fieldKey":"assetNo","label":"内部资产编号","type":"input","required":false,"span":12}]}',
 '{"columns":24}', NULL, '动态表单示例：数量达到 5 增加资产管理员审批', 0, 'system');

INSERT IGNORE INTO `wf_definition` (
  `id`, `category_id`, `process_name`, `process_key`, `description`, `form_type`, `form_id`, `business_type`,
  `draft_config`, `start_scope`, `start_scope_config`, `advanced_config`,
  `current_version`, `publish_status`, `sort`, `status`, `create_by`
) VALUES (
  2, 4, '设备领用', 'EQUIPMENT_APPLY', '部门负责人审批；数量>=5 时资产管理员复核',
  1, 2, NULL,
  '{"nodes":[{"id":"start","type":"start","name":"发起申请","next":"approve_leader","fieldAccess":{"deviceType":"edit","quantity":"edit","purpose":"edit","assetNo":"hidden"}},{"id":"approve_leader","type":"approve","name":"部门负责人","assigneeType":"deptLeader","approvalMode":"or","allowReturn":true,"allowTransfer":true,"allowAddSign":true,"allowDelegate":true,"dueHours":24,"remindBeforeHours":2,"escalateAfterHours":24,"fieldAccess":{"deviceType":"readonly","quantity":"readonly","purpose":"readonly","assetNo":"hidden"},"next":"cond_qty"},{"id":"cond_qty","type":"condition","name":"数量是否达到5","branches":[{"id":"high","name":"数量较多","priority":1,"defaultBranch":false,"logic":"and","conditions":[{"field":"quantity","op":"gte","value":5}],"next":"approve_asset"},{"id":"normal","name":"普通数量","priority":99,"defaultBranch":true,"conditions":[],"next":"cc_starter"}]},{"id":"approve_asset","type":"approve","name":"资产管理员","assigneeType":"deptPost","deptId":1,"postId":2,"approvalMode":"or","allowReturn":true,"allowTransfer":true,"allowAddSign":true,"allowDelegate":false,"dueHours":24,"fieldAccess":{"deviceType":"readonly","quantity":"readonly","purpose":"hidden","assetNo":"edit"},"next":"cc_starter"},{"id":"cc_starter","type":"cc","name":"抄送发起人","ccUserIds":[],"next":"end"},{"id":"end","type":"end","name":"结束"}]}',
  1, '{"scope":1}', '{"allowWithdraw":true,"forbidSelfApprove":true}',
  0, 0, 2, 0, 'system'
);

DROP PROCEDURE IF EXISTS `wf_add_column`;
