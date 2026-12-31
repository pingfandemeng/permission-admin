package com.example.permission.common.constant;

/**
 * 全局常量
 */
public interface Constants {

    /** 超级管理员角色标识 */
    String ROLE_ADMIN = "admin";

    /** 超级管理员用户ID（内置，禁止删除/停用） */
    Long SUPER_ADMIN_ID = 1L;

    /** 通配权限：拥有全部权限 */
    String ALL_PERMISSION = "*:*:*";

    /** 菜单类型：目录 */
    String MENU_TYPE_DIR = "M";
    /** 菜单类型：菜单 */
    String MENU_TYPE_MENU = "C";
    /** 菜单类型：按钮 */
    String MENU_TYPE_BUTTON = "F";

    /** 状态：正常 */
    Integer STATUS_NORMAL = 0;
    /** 状态：停用 */
    Integer STATUS_DISABLED = 1;

    /** 业务类型：其他 */
    int BUSINESS_OTHER = 0;
    /** 业务类型：新增 */
    int BUSINESS_INSERT = 1;
    /** 业务类型：修改 */
    int BUSINESS_UPDATE = 2;
    /** 业务类型：删除 */
    int BUSINESS_DELETE = 3;
    /** 业务类型：授权 */
    int BUSINESS_GRANT = 4;
    /** 业务类型：清空 */
    int BUSINESS_CLEAN = 5;
    /** 业务类型：审批办理 */
    int BUSINESS_APPROVE = 6;

    /** 密码长度下限/上限 */
    int PASSWORD_MIN_LENGTH = 6;
    int PASSWORD_MAX_LENGTH = 64;

    /** 配置键：日志保留天数 / 登录失败锁定 / 限流阈值 */
    String CFG_LOG_RETENTION_DAYS = "sys.log.retentionDays";
    String CFG_LOGIN_MAX_FAIL = "sys.login.maxFailCount";
    String CFG_LOGIN_LOCK_MINUTES = "sys.login.lockMinutes";
    String CFG_RATE_LIMIT_LOGIN = "sys.rate.limit.login";
    String CFG_RATE_LIMIT_CAPTCHA = "sys.rate.limit.captcha";
    String CFG_RATE_LIMIT_CRYPTO_HANDSHAKE = "sys.rate.limit.crypto.handshake";
    String CFG_RATE_LIMIT_CRYPTO_INIT = "sys.rate.limit.crypto.init";
    String CFG_PASSWORD_MAX_LENGTH = "sys.password.maxLength";

    /** 登录会话策略：1=单端登录（新登录踢掉旧会话），0=允许多端登录 */
    String CFG_LOGIN_SINGLE_SESSION = "sys.login.singleSession";

    /** 公告类型：通知 / 公告 */
    int NOTICE_TYPE_NOTIFY = 1;
    int NOTICE_TYPE_NOTICE = 2;
}
