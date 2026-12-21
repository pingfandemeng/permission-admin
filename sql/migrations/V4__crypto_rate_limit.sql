-- V4：国密接口加密握手限流参数（幂等，可重复执行）

-- 说明：握手限流阈值不写死在 application.yml，统一放 sys_config，与现有登录/验证码限流一致。
-- - sys.rate.limit.crypto.handshake：POST /crypto/handshake（SM2 解密开销大，主要限流）
-- - sys.rate.limit.crypto.init：GET /crypto/handshake（宽松防刷，避免 NAT 出口误伤）
INSERT IGNORE INTO `sys_config` (`config_name`, `config_key`, `config_value`, `config_type`, `remark`, `create_by`) VALUES
('国密握手提交限流阈值', 'sys.rate.limit.crypto.handshake', '120', 1, '同一IP每分钟允许提交加密握手的次数，0 表示不限流', 'system'),
('国密握手初始化限流阈值', 'sys.rate.limit.crypto.init', '300', 1, '同一IP每分钟允许获取握手初始化的次数，0 表示不限流', 'system');
