package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.UpdateUtils;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.dto.WfActionDTO;
import com.example.permission.modules.workflow.dto.WfCollabDTO;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.entity.WfFormRevision;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfNodeInstance;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.entity.WfTaskHistory;
import com.example.permission.modules.workflow.mapper.WfFormRevisionMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfNodeInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfTaskHistoryMapper;
import com.example.permission.modules.workflow.mapper.WfTaskMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 工作流引擎公共支撑：登录校验、行锁、任务取消、节点关闭、实例结束、历史记录、编号生成等基础能力
 */
@Service
@RequiredArgsConstructor
public class WfEngineSupport {

    private final WfInstanceMapper instanceMapper;
    private final WfTaskMapper taskMapper;
    private final WfNodeInstanceMapper nodeMapper;
    private final WfTaskHistoryMapper historyMapper;
    private final WfFormRevisionMapper formRevisionMapper;
    private final WfIncidentService incidentService;
    private final StringRedisTemplate redisTemplate;
    private final WfJson wfJson;

    public LoginUser requireLogin() {
        LoginUser login = SecurityUtils.getLoginUser();
        if (login == null || login.getUserId() == null) {
            throw new ServiceException(401, "未登录或登录已过期");
        }
        return login;
    }

    public String displayName(LoginUser login) {
        return StringUtils.hasText(login.getNickname()) ? login.getNickname() : login.getUsername();
    }

    public String userName(SysUser user) {
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }

    public int nvl(Integer value) {
        return value == null ? 0 : value;
    }

    public String requestId(WfActionDTO dto) {
        if (dto != null && StringUtils.hasText(dto.getRequestId())) {
            return dto.getRequestId().trim();
        }
        return UUID.randomUUID().toString().replace("-", "");
    }

    public WfActionDTO toAction(WfCollabDTO dto) {
        WfActionDTO action = new WfActionDTO();
        if (dto != null) {
            action.setOpinion(dto.getOpinion());
            action.setReason(dto.getReason());
            action.setRequestId(dto.getRequestId());
        }
        return action;
    }

    public WfInstance lockRunning(Long instanceId) {
        WfInstance instance = instanceMapper.selectForUpdate(instanceId);
        if (instance == null) {
            throw new ServiceException("流程实例不存在");
        }
        if (instance.getStatus() == null || instance.getStatus() != WfConstants.INST_RUNNING) {
            throw new ServiceException("流程已结束或当前不可处理");
        }
        return instance;
    }

    public void cancelOpenTasks(Long instanceId, String reason) {
        List<WfTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .in(WfTask::getStatus, WfConstants.TASK_WAITING, WfConstants.TASK_PENDING));
        for (WfTask task : tasks) {
            task.setStatus(WfConstants.TASK_CANCELLED);
            task.setCancelReason(reason);
            UpdateUtils.requireUpdated(taskMapper.updateById(task));
        }
    }

    public void cancelOpenTasksOfRun(String runId, String reason) {
        List<WfTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getNodeRunId, runId)
                .in(WfTask::getStatus, WfConstants.TASK_WAITING, WfConstants.TASK_PENDING));
        for (WfTask task : tasks) {
            task.setStatus(WfConstants.TASK_CANCELLED);
            task.setCancelReason(reason);
            UpdateUtils.requireUpdated(taskMapper.updateById(task));
        }
    }

    public void closeNode(WfNodeInstance node, int status) {
        node.setStatus(status);
        node.setEndTime(LocalDateTime.now());
        if (node.getStartTime() != null) {
            node.setDuration(Duration.between(node.getStartTime(), node.getEndTime()).toMillis());
        }
        UpdateUtils.requireUpdated(nodeMapper.updateById(node));
    }

    public void finish(WfInstance instance, int status, String reason) {
        LocalDateTime now = LocalDateTime.now();
        Long duration = instance.getStartTime() == null ? null : Duration.between(instance.getStartTime(), now).toMillis();
        int currentVersion = nvl(instance.getLockVersion());
        int nextVersion = currentVersion + 1;
        instance.setStatus(status);
        instance.setEndTime(now);
        instance.setEndReason(reason);
        instance.setCurrentNodeId(null);
        instance.setCurrentNodeName(null);
        instance.setCurrentNodeRunId(null);
        instance.setDuration(duration);
        // updateById 默认忽略 null，结束时必须显式清空当前节点；同时按乐观锁版本号更新
        int updated = instanceMapper.update(null, new LambdaUpdateWrapper<WfInstance>()
                .eq(WfInstance::getId, instance.getId())
                .eq(WfInstance::getLockVersion, currentVersion)
                .set(WfInstance::getStatus, status)
                .set(WfInstance::getEndTime, now)
                .set(WfInstance::getEndReason, reason)
                .set(WfInstance::getDuration, duration)
                .set(WfInstance::getCurrentNodeId, null)
                .set(WfInstance::getCurrentNodeName, null)
                .set(WfInstance::getCurrentNodeRunId, null)
                .set(WfInstance::getBusinessStatus, instance.getBusinessStatus())
                .set(WfInstance::getLockVersion, nextVersion));
        if (updated <= 0) {
            throw new ServiceException("流程实例已被修改，请刷新后重试");
        }
        instance.setLockVersion(nextVersion);
    }

    public void hang(WfInstance instance, String message) {
        instance.setStatus(WfConstants.INST_ERROR);
        instance.setErrorMsg(message);
        UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
        writeHistory(instance, null, null, "ERROR", null, null, message,
                "error-" + instance.getId() + "-" + System.currentTimeMillis(), 1, null);
        incidentService.open(instance, "ENGINE", instance.getTitle(), message, instance.getCurrentNodeId(), null, null);
    }

    /** 流转到审批节点：显式清空历史 error_msg，并按乐观锁版本更新当前节点 */
    public void acquireNode(WfInstance instance, String nodeId, String nodeName, String runId) {
        int currentVersion = nvl(instance.getLockVersion());
        int nextVersion = currentVersion + 1;
        int updated = instanceMapper.update(null, new LambdaUpdateWrapper<WfInstance>()
                .eq(WfInstance::getId, instance.getId())
                .eq(WfInstance::getLockVersion, currentVersion)
                .set(WfInstance::getCurrentNodeId, nodeId)
                .set(WfInstance::getCurrentNodeName, nodeName)
                .set(WfInstance::getCurrentNodeRunId, runId)
                .set(WfInstance::getStatus, WfConstants.INST_RUNNING)
                .set(WfInstance::getErrorMsg, null)
                .set(WfInstance::getLockVersion, nextVersion));
        if (updated <= 0) {
            throw new ServiceException("流程实例已被修改，请刷新后重试");
        }
        instance.setCurrentNodeId(nodeId);
        instance.setCurrentNodeName(nodeName);
        instance.setCurrentNodeRunId(runId);
        instance.setStatus(WfConstants.INST_RUNNING);
        instance.setErrorMsg(null);
        instance.setLockVersion(nextVersion);
    }

    public void writeHistory(WfInstance instance, WfTask task, ProcessNode node, String action,
                             LoginUser login, String opinion, String reason, String requestId, int seq, Object form) {
        WfTaskHistory history = new WfTaskHistory();
        history.setInstanceId(instance.getId());
        history.setTaskId(task == null ? null : task.getId());
        history.setNodeId(node == null ? instance.getCurrentNodeId() : node.getId());
        history.setNodeName(node == null ? instance.getCurrentNodeName() : node.getName());
        history.setNodeRunId(task == null ? instance.getCurrentNodeRunId() : task.getNodeRunId());
        history.setActionType(action);
        history.setOperatorType(login == null ? 2 : 1);
        history.setOperatorId(login == null ? null : login.getUserId());
        history.setOperatorName(login == null ? "系统" : displayName(login));
        history.setBeforeStatus(instance.getStatus());
        history.setAfterStatus(instance.getStatus());
        history.setOpinion(opinion);
        history.setReason(reason);
        history.setFormSnapshot(form == null ? null : wfJson.write(form));
        history.setRequestId(StringUtils.hasText(requestId) ? requestId : UUID.randomUUID().toString().replace("-", ""));
        history.setActionSeq(seq);
        history.setOperateTime(LocalDateTime.now());
        history.setCreateTime(LocalDateTime.now());
        try {
            historyMapper.insert(history);
        } catch (DuplicateKeyException ignored) {
            // 重复请求不重复记历史
        }
    }

    public String nextNo(String prefix) {
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String key = "wf:no:" + prefix + ":" + day;
        Long seq = redisTemplate.opsForValue().increment(key);
        if (seq != null && seq == 1L) {
            redisTemplate.expire(key, Duration.ofDays(2));
        }
        return prefix + day + String.format("%04d", seq == null ? 1 : seq);
    }

    public void saveRevision(WfInstance instance, int rev, String runId, Long userId,
                             Map<String, Object> form, Collection<String> changed) {
        WfFormRevision row = new WfFormRevision();
        row.setInstanceId(instance.getId());
        row.setRevisionNo(rev);
        row.setNodeRunId(runId);
        row.setSubmitterId(userId);
        row.setFormData(wfJson.write(form));
        row.setChangedKeys(changed == null ? null : wfJson.write(changed));
        row.setCreateTime(LocalDateTime.now());
        formRevisionMapper.insert(row);
    }

    public WfTask copySeat(WfTask task, SysUser target) {
        WfTask next = new WfTask();
        next.setTaskNo(nextNo("TK"));
        next.setInstanceId(task.getInstanceId());
        next.setNodeId(task.getNodeId());
        next.setNodeName(task.getNodeName());
        next.setNodeRunId(task.getNodeRunId());
        next.setTaskType(task.getTaskType() == null ? WfConstants.TASK_TYPE_APPROVE : task.getTaskType());
        next.setApprovalMode(task.getApprovalMode());
        next.setAssigneeType(task.getAssigneeType());
        next.setAssigneeId(target.getId());
        next.setAssigneeName(userName(target));
        next.setOriginalAssigneeId(task.getOriginalAssigneeId());
        next.setOriginalAssigneeName(task.getOriginalAssigneeName());
        next.setSourceRoleId(task.getSourceRoleId());
        next.setParentTaskId(task.getId());
        next.setSlotNo(task.getSlotNo());
        next.setAssignmentNo((task.getAssignmentNo() == null ? 1 : task.getAssignmentNo()) + 1);
        next.setSequenceNo(task.getSequenceNo());
        next.setStatus(WfConstants.TASK_PENDING);
        next.setReceiveTime(LocalDateTime.now());
        next.setDueTime(task.getDueTime());
        next.setRemindBeforeTime(task.getRemindBeforeTime());
        next.setRemindStage(task.getRemindStage());
        next.setUrgeCount(0);
        next.setLockVersion(0);
        return next;
    }

    public void applyDue(WfTask task, ProcessNode node) {
        int hours = node.getDueHours() == null ? 24 : node.getDueHours();
        if (hours <= 0) {
            return;
        }
        LocalDateTime due = LocalDateTime.now().plusHours(hours);
        task.setDueTime(due);
        int before = node.getRemindBeforeHours() == null ? 2 : node.getRemindBeforeHours();
        task.setRemindBeforeTime(due.minusHours(Math.max(before, 0)));
        task.setRemindStage(0);
    }
}
