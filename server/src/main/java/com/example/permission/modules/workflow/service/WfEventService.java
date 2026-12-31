package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
        List<WfEvent> events = eventMapper.selectList(new LambdaQueryWrapper<WfEvent>()
                .in(WfEvent::getStatus, WfConstants.EVENT_PENDING, WfConstants.EVENT_RETRY)
                .le(WfEvent::getNextRetryTime, LocalDateTime.now())
                .last("LIMIT 20"));
        for (WfEvent event : events) {
            execute(event.getId());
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
        event.setStatus(WfConstants.EVENT_RUNNING);
        event.setLastExecuteTime(LocalDateTime.now());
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
            event.setStatus(WfConstants.EVENT_SUCCESS);
            event.setCompleteTime(LocalDateTime.now());
            event.setErrorMsg(null);
            eventMapper.updateById(event);
            instance.setBusinessStatus(WfConstants.BIZ_SUCCESS);
            UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
            messageService.send(instance.getId(), null, null, WfConstants.MSG_BIZ,
                    "授权已生效", instance.getTitle() + " 已完成业务处理",
                    null, "系统", instance.getStarterId(), instance.getStarterName(),
                    "biz:" + instance.getId());
        } catch (Exception e) {
            log.warn("工作流业务事件执行失败 eventId={} msg={}", eventId, e.getMessage());
            int retry = event.getRetryCount() == null ? 0 : event.getRetryCount();
            retry++;
            event.setRetryCount(retry);
            event.setErrorMsg(trim(e.getMessage()));
            if (retry >= (event.getMaxRetryCount() == null ? 5 : event.getMaxRetryCount())) {
                event.setStatus(WfConstants.EVENT_DEAD);
            } else {
                event.setStatus(WfConstants.EVENT_RETRY);
                event.setNextRetryTime(LocalDateTime.now().plusMinutes(Math.min(retry, 5)));
            }
            eventMapper.updateById(event);
            if (instance != null) {
                instance.setBusinessStatus(WfConstants.BIZ_FAILED);
                instance.setErrorMsg(trim(e.getMessage()));
                instanceMapper.updateById(instance);
            }
        }
    }

    private String trim(String msg) {
        if (msg == null) {
            return "业务执行失败";
        }
        return msg.length() > 500 ? msg.substring(0, 500) : msg;
    }
}
