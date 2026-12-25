package com.example.permission.common.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 事务提交后再执行副作用（踢下线、清缓存等 Redis 操作）：
 * <ul>
 *   <li>事务内注册 afterCommit，回滚时不执行，避免"库回滚了、人却被踢下线"；</li>
 *   <li>无事务时直接执行；</li>
 *   <li>副作用失败只告警，不影响业务结果。</li>
 * </ul>
 */
@Slf4j
public final class TxAfterCommit {

    private TxAfterCommit() {
    }

    public static void run(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    runQuietly(action);
                }
            });
        } else {
            runQuietly(action);
        }
    }

    private static void runQuietly(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            log.warn("事务提交后的副作用执行失败: {}", e.getMessage());
        }
    }
}
