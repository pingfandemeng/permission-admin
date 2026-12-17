-- V3：登录会话策略 + 在线活跃时间（幂等，可重复执行）

-- 1) 新增参数：单端登录开关（1=只允许一个在线会话，新登录踢掉旧会话；0=允许多端在线）
INSERT IGNORE INTO `sys_config` (`config_name`, `config_key`, `config_value`, `config_type`, `remark`, `create_by`) VALUES
('单端登录', 'sys.login.singleSession', '0', 1, '1=同一账号只允许一个在线会话（新登录踢掉旧会话），0=允许多端同时在线', 'system');

-- 2) 超级管理员角色授予可能新增的菜单（保持一致，无新增则不影响）
-- 注：本期未新增菜单权限点
