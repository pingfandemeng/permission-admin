package com.example.permission.modules.workflow.constant;

/**
 * 工作流状态与类型常量
 */
public final class WfConstants {

    private WfConstants() {
    }

    public static final String BIZ_ROLE_APPLY = "ROLE_APPLY";
    public static final String HANDLER_ROLE_APPLY = "roleApplyHandler";

    public static final int FORM_DYNAMIC = 1;
    public static final int FORM_BUSINESS = 2;

    public static final int SCOPE_ALL = 1;
    public static final int SCOPE_USER = 2;
    public static final int SCOPE_ROLE = 3;

    public static final int PUBLISH_NONE = 0;
    public static final int PUBLISH_DONE = 1;
    public static final int PUBLISH_DIRTY = 2;

    public static final int INST_DRAFT = 0;
    public static final int INST_RUNNING = 1;
    public static final int INST_APPROVED = 2;
    public static final int INST_REJECTED = 3;
    public static final int INST_WITHDRAWN = 4;
    public static final int INST_RETURNED = 5;
    public static final int INST_TERMINATED = 6;
    public static final int INST_ERROR = 7;
    public static final int INST_SUSPENDED = 8;

    public static final int BIZ_NONE = 0;
    public static final int BIZ_WAITING = 1;
    public static final int BIZ_RUNNING = 2;
    public static final int BIZ_SUCCESS = 3;
    public static final int BIZ_FAILED = 4;

    public static final int NODE_PENDING = 0;
    public static final int NODE_RUNNING = 1;
    public static final int NODE_PASSED = 2;
    public static final int NODE_REJECTED = 3;
    public static final int NODE_CANCELLED = 4;
    public static final int NODE_RETURNED = 5;
    public static final int NODE_ERROR = 6;

    public static final int TASK_WAITING = 0;
    public static final int TASK_PENDING = 1;
    public static final int TASK_DONE = 2;
    public static final int TASK_CANCELLED = 3;
    public static final int TASK_TRANSFERRED = 4;
    public static final int TASK_SUSPENDED = 5;

    public static final int RESULT_APPROVE = 1;
    public static final int RESULT_REJECT = 2;
    public static final int RESULT_RETURN = 3;

    public static final int MODE_OR = 1;
    public static final int MODE_AND = 2;
    public static final int MODE_SEQ = 3;

    public static final int ASSIGNEE_USER = 1;
    public static final int ASSIGNEE_ROLE = 2;
    public static final int ASSIGNEE_DEPT = 3;

    public static final int TASK_TYPE_APPROVE = 1;
    public static final int TASK_TYPE_SIGN = 2;

    public static final int MSG_URGE = 6;
    public static final int MSG_TIMEOUT = 7;
    public static final int MSG_RETURNED = 4;
    public static final int MSG_TRANSFER = 9;

    public static final int EVENT_PENDING = 0;
    public static final int EVENT_RUNNING = 1;
    public static final int EVENT_SUCCESS = 2;
    public static final int EVENT_RETRY = 3;
    public static final int EVENT_DEAD = 4;

    public static final int GRANT_PENDING = 0;
    public static final int GRANT_ACTIVE = 1;
    public static final int GRANT_EXPIRED = 2;
    public static final int GRANT_REVOKED = 3;
    public static final int GRANT_FAILED = 4;

    public static final int MSG_TODO = 1;
    public static final int MSG_APPROVED = 2;
    public static final int MSG_REJECTED = 3;
    public static final int MSG_WITHDRAWN = 5;
    public static final int MSG_CC = 8;
    public static final int MSG_BIZ = 11;
}
