package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.permission.common.util.TxAfterCommit;
import com.example.permission.common.util.UpdateUtils;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.entity.WfEvent;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.mapper.WfEventMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.support.WfJson;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WfEventService {

    /** 执行租约（分钟）：超过该时间仍为 RUNNING 视为执行者已宕机，可回收重试 */
    private static final int EXECUTE_LOCK_MINUTES = 10;
    private static final String LOCK_OWNER = "worker-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

    private final WfEventMapper eventMapper;
    private final WfInstanceMapper instanceMapper;
    private final RoleApplyService roleApplyService;
    private final WfMessageService messageService;
    private final WfJson wfJson;

    public void publishApproved(WfInstance instance) {
        if (!WfConstants.BIZ_ROLE_APPLY.equals(instance.getBusinessType())) {
            instance.setBusinessStatus(WfConstants.BIZ_NONE);
            UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
            return;
        }
        instance.setBusinessStatus(WfConstants.BIZ_WAITING);
        UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
        WfEvent event = new WfEvent();
        event.setEventNo("EVT" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        event.setInstanceId(instance.getId());
        event.setEventType("PROCESS_APPROVED");
        event.setBusinessType(instance.getBusinessType());
        event.setBusinessId(instance.getBusinessId());
        event.setHandlerKey(WfConstants.HANDLER_ROLE_APPLY);
        Map<String, Object> data = new HashMap<String, Object>();
        data.put("instanceId", instance.getId());
        data.put("starterId", instance.getStarterId());
        event.setEventData(wfJson.write(data));
        event.setStatus(WfConstants.EVENT_PENDING);
        event.setRetryCount(0);
        event.setMaxRetryCount(5);
        event.setNextRetryTime(LocalDateTime.now());
        event.setIdempotentKey("PROCESS_APPROVED:" + instance.getId());
        event.setLockVersion(0);
        try {
            eventMapper.insert(event);
        } catch (DuplicateKeyException ignored) {
            return;
        }
        final Long eventId = event.getId();
        TxAfterCommit.run(new Runnable() {
            @Override
            public void run() {
                execute(eventId);
            }
        });
    }

    public void retryDueEvents() {
        recoverStaleRunning();
        List<WfEvent> events = eventMapper.selectList(new LambdaQueryWrapper<WfEvent>()
                .in(WfEvent::getStatus, WfConstants.EVENT_PENDING, WfConstants.EVENT_RETRY)
                .le(WfEvent::getNextRetryTime, LocalDateTime.now())
                .orderByAsc(WfEvent::getNextRetryTime)
                .last("LIMIT 20"));
        for (WfEvent event : events) {
            execute(event.getId());
        }
    }

    /**
     * 回收执行租约已过期的 RUNNING 事件（如执行过程中实例宕机），重新放回重试队列
     */
    public void recoverStaleRunning() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime fallbackBefore = now.minusMinutes(EXECUTE_LOCK_MINUTES);
        List<WfEvent> stale = eventMapper.selectList(new LambdaQueryWrapper<WfEvent>()
                .eq(WfEvent::getStatus, WfConstants.EVENT_RUNNING)
                .and(w -> w.lt(WfEvent::getLockExpireTime, now)
                        .or(s -> s.isNull(WfEvent::getLockExpireTime)
                                .isNotNull(WfEvent::getLastExecuteTime)
                                .lt(WfEvent::getLastExecuteTime, fallbackBefore)))
                .orderByAsc(WfEvent::getId)
                .last("LIMIT 20"));
        for (WfEvent event : stale) {
            int retry = (event.getRetryCount() == null ? 0 : event.getRetryCount()) + 1;
            event.setRetryCount(retry);
            event.setErrorMsg(trim("执行超时，已自动回收重试"));
            if (retry >= (event.getMaxRetryCount() == null ? 5 : event.getMaxRetryCount())) {
                event.setStatus(WfConstants.EVENT_DEAD);
            } else {
                event.setStatus(WfConstants.EVENT_RETRY);
                event.setNextRetryTime(now);
            }
            if (eventMapper.updateById(event) > 0) {
                log.warn("回收超时事件 eventId={} retry={} status={}", event.getId(), retry, event.getStatus());
            } else {
                log.warn("回收超时事件更新冲突，跳过 eventId={}", event.getId());
            }
        }
    }

    public void execute(Long eventId) {
        WfEvent event = eventMapper.selectById(eventId);
        if (event == null) {
            return;
        }
        if (event.getStatus() != null && (event.getStatus() == WfConstants.EVENT_SUCCESS || event.getStatus() == WfConstants.EVENT_DEAD)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        event.setStatus(WfConstants.EVENT_RUNNING);
        event.setLastExecuteTime(now);
        event.setLockOwner(LOCK_OWNER);
        event.setLockExpireTime(now.plusMinutes(EXECUTE_LOCK_MINUTES));
        // 乐观锁抢占执行权：并发场景下更新失败说明事件已被其他线程/实例处理
        if (eventMapper.updateById(event) <= 0) {
            return;
        }
        WfInstance instance = instanceMapper.selectById(event.getInstanceId());
        try {
            if (instance == null) {
                throw new IllegalStateException("流程实例不存在");
            }
            instance.setBusinessStatus(WfConstants.BIZ_RUNNING);
            UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
            if (WfConstants.HANDLER_ROLE_APPLY.equals(event.getHandlerKey())) {
                roleApplyService.grant(instance);
            }
            instance.setBusinessStatus(WfConstants.BIZ_SUCCESS);
            UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
            markSuccess(event);
            messageService.send(instance.getId(), null, null, WfConstants.MSG_BIZ,
                    "授权已生效", instance.getTitle() + " 已完成业务处理",
                    null, "系统", instance.getStarterId(), instance.getStarterName(),
                    "biz:" + instance.getId());
        } catch (Exception e) {
            String errorMsg = trim(e.getMessage());
            log.warn("工作流业务事件执行失败 eventId={} msg={}", eventId, errorMsg);
            markFailed(eventId, errorMsg);
            if (event.getInstanceId() != null) {
                WfInstance latest = instanceMapper.selectById(event.getInstanceId());
                if (latest != null) {
                    latest.setBusinessStatus(WfConstants.BIZ_FAILED);
                    latest.setErrorMsg(errorMsg);
                    instanceMapper.updateById(latest);
                }
            }
        }
    }

    /** 成功状态回写：显式清空历史 error_msg，并按乐观锁版本号更新 */
    private void markSuccess(WfEvent event) {
        LocalDateTime completeTime = LocalDateTime.now();
        int currentVersion = event.getLockVersion() == null ? 0 : event.getLockVersion();
        int nextVersion = currentVersion + 1;
        UpdateUtils.requireUpdated(eventMapper.update(null, new LambdaUpdateWrapper<WfEvent>()
                .eq(WfEvent::getId, event.getId())
                .eq(WfEvent::getLockVersion, currentVersion)
                .set(WfEvent::getStatus, WfConstants.EVENT_SUCCESS)
                .set(WfEvent::getCompleteTime, completeTime)
                .set(WfEvent::getErrorMsg, null)
                .set(WfEvent::getLockVersion, nextVersion)));
        event.setStatus(WfConstants.EVENT_SUCCESS);
        event.setCompleteTime(completeTime);
        event.setErrorMsg(null);
        event.setLockVersion(nextVersion);
    }

    /** 失败状态回写：基于最新记录重算重试次数，避免使用过期实体版本 */
    private void markFailed(Long eventId, String errorMsg) {
        WfEvent latest = eventMapper.selectById(eventId);
        if (latest == null || latest.getStatus() == null || latest.getStatus() != WfConstants.EVENT_RUNNING) {
            return;
        }
        int retry = (latest.getRetryCount() == null ? 0 : latest.getRetryCount()) + 1;
        latest.setRetryCount(retry);
        latest.setErrorMsg(errorMsg);
        if (retry >= (latest.getMaxRetryCount() == null ? 5 : latest.getMaxRetryCount())) {
            latest.setStatus(WfConstants.EVENT_DEAD);
        } else {
            latest.setStatus(WfConstants.EVENT_RETRY);
            latest.setNextRetryTime(LocalDateTime.now().plusMinutes(Math.min(retry, 5)));
        }
        if (eventMapper.updateById(latest) <= 0) {
            log.warn("事件失败状态回写冲突，将由超时回收处理 eventId={}", eventId);
        }
    }

    private String trim(String msg) {
        if (msg == null) {
            return "业务执行失败";
        }
        return msg.length() > 500 ? msg.substring(0, 500) : msg;
    }
}
