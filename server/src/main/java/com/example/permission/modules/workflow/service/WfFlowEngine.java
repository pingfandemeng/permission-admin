package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.util.UpdateUtils;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.engine.ConditionEvaluator;
import com.example.permission.modules.workflow.engine.ProcessBranch;
import com.example.permission.modules.workflow.engine.ProcessGraph;
import com.example.permission.modules.workflow.engine.ProcessGraphParser;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.entity.WfCc;
import com.example.permission.modules.workflow.entity.WfDelegation;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfNodeInstance;
import com.example.permission.modules.workflow.entity.WfSignGroup;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.mapper.WfCcMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionVersionMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfNodeInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfSignGroupMapper;
import com.example.permission.modules.workflow.mapper.WfTaskMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 流程流转引擎：节点推进、审批人解析、会签/或签/依次审批、抄送与结束流转
 */
@Service
@RequiredArgsConstructor
public class WfFlowEngine {

    private final WfEngineSupport support;
    private final WfDefinitionVersionMapper versionMapper;
    private final WfInstanceMapper instanceMapper;
    private final WfNodeInstanceMapper nodeMapper;
    private final WfTaskMapper taskMapper;
    private final WfCcMapper ccMapper;
    private final WfSignGroupMapper signGroupMapper;
    private final UserMapper userMapper;
    private final ProcessGraphParser graphParser;
    private final ConditionEvaluator conditionEvaluator;
    private final WfJson wfJson;
    private final WfMessageService messageService;
    private final WfEventService eventService;
    private final AssigneeResolver assigneeResolver;
    private final WfDelegationService delegationService;

    public void enter(WfInstance instance, ProcessGraph graph, String nodeId, WfDefinitionVersion version, String requestId) {
        int guard = 0;
        String current = nodeId;
        while (current != null && guard++ < 50) {
            ProcessNode node = graph.require(current);
            if ("end".equals(node.getType())) {
                support.finish(instance, WfConstants.INST_APPROVED, "审批通过");
                support.writeHistory(instance, null, node, "FINISH", null, null, "流程结束",
                        "finish-" + instance.getId(), 1, null);
                messageService.send(instance.getId(), null, null, WfConstants.MSG_APPROVED,
                        "申请已通过", instance.getTitle(), null, "系统",
                        instance.getStarterId(), instance.getStarterName(), "approved:" + instance.getId());
                eventService.publishApproved(instance);
                return;
            }
            if ("condition".equals(node.getType())) {
                JsonNode form = wfJson.readTree(instance.getFormData());
                ProcessBranch branch = conditionEvaluator.choose(node, form);
                if (branch == null) {
                    support.hang(instance, "条件节点没有可走的分支");
                    return;
                }
                recordAutoNode(instance, node, branch.getId());
                current = branch.getNext();
                continue;
            }
            if ("cc".equals(node.getType())) {
                doCc(instance, node);
                recordAutoNode(instance, node, null);
                current = node.getNext();
                continue;
            }
            if ("approve".equals(node.getType())) {
                openApprove(instance, node, version);
                return;
            }
            support.hang(instance, "不支持的节点类型");
            return;
        }
        support.hang(instance, "流程流转超过最大步数");
    }

    private void openApprove(WfInstance instance, ProcessNode node, WfDefinitionVersion version) {
        List<SysUser> users = assigneeResolver.resolve(node, instance);
        if (forbidSelfApprove(version)) {
            List<SysUser> filtered = new ArrayList<SysUser>();
            for (SysUser user : users) {
                if (!instance.getStarterId().equals(user.getId())) {
                    filtered.add(user);
                }
            }
            users = filtered;
        }
        if (users.isEmpty()) {
            support.hang(instance, "节点「" + node.getName() + "」没有可用审批人");
            return;
        }
        int mode = modeOf(node.getApprovalMode());
        String runId = "RUN" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        int executionNo = nextExecution(instance.getId(), node.getId());
        WfNodeInstance nodeInstance = new WfNodeInstance();
        nodeInstance.setInstanceId(instance.getId());
        nodeInstance.setNodeRunId(runId);
        nodeInstance.setNodeId(node.getId());
        nodeInstance.setNodeName(node.getName());
        nodeInstance.setNodeType(node.getType());
        nodeInstance.setExecutionNo(executionNo);
        nodeInstance.setApprovalMode(mode);
        nodeInstance.setTotalCount(users.size());
        nodeInstance.setApprovedCount(0);
        nodeInstance.setRejectedCount(0);
        nodeInstance.setRequiredCount(mode == WfConstants.MODE_OR ? 1 : users.size());
        nodeInstance.setStatus(WfConstants.NODE_RUNNING);
        nodeInstance.setStartTime(LocalDateTime.now());
        nodeInstance.setLockVersion(0);
        nodeMapper.insert(nodeInstance);

        int slot = 1;
        for (SysUser user : users) {
            WfTask task = new WfTask();
            task.setTaskNo(support.nextNo("TK"));
            task.setInstanceId(instance.getId());
            task.setNodeId(node.getId());
            task.setNodeName(node.getName());
            task.setNodeRunId(runId);
            task.setTaskType(WfConstants.TASK_TYPE_APPROVE);
            task.setApprovalMode(mode);
            SysUser actual = applyDelegation(user, node, instance);
            task.setAssigneeType(assigneeTypeOf(node.getAssigneeType()));
            task.setAssigneeId(actual.getId());
            task.setAssigneeName(support.userName(actual));
            task.setOriginalAssigneeId(user.getId());
            task.setOriginalAssigneeName(support.userName(user));
            if (!actual.getId().equals(user.getId())) {
                WfDelegation matched = delegationService.match(user.getId(), instance.getProcessKey());
                task.setDelegateId(matched == null ? null : matched.getId());
            }
            if ("role".equals(node.getAssigneeType()) && node.getAssigneeIds() != null && node.getAssigneeIds().size() == 1) {
                task.setSourceRoleId(node.getAssigneeIds().get(0));
            }
            task.setSlotNo(slot);
            task.setAssignmentNo(1);
            task.setSequenceNo(slot);
            boolean active = mode != WfConstants.MODE_SEQ || slot == 1;
            task.setStatus(active ? WfConstants.TASK_PENDING : WfConstants.TASK_WAITING);
            task.setReceiveTime(active ? LocalDateTime.now() : null);
            if (active) {
                support.applyDue(task, node);
            }
            task.setUrgeCount(0);
            task.setLockVersion(0);
            taskMapper.insert(task);
            if (active) {
                messageService.send(instance.getId(), task.getId(), null, WfConstants.MSG_TODO,
                        "待你审批", instance.getTitle(), instance.getStarterId(), instance.getStarterName(),
                        actual.getId(), support.userName(actual), "todo:" + task.getId());
            }
            slot++;
        }
        support.acquireNode(instance, node.getId(), node.getName(), runId);
    }

    private void doCc(WfInstance instance, ProcessNode node) {
        List<Long> userIds = new ArrayList<Long>();
        if (node.getCcUserIds() == null || node.getCcUserIds().isEmpty()) {
            userIds.add(instance.getStarterId());
        } else {
            userIds.addAll(node.getCcUserIds());
        }
        String runId = instance.getCurrentNodeRunId() == null ? "CC" + instance.getId() : instance.getCurrentNodeRunId() + "-CC";
        for (Long userId : userIds) {
            SysUser user = userMapper.selectById(userId);
            if (user == null) {
                continue;
            }
            WfCc cc = new WfCc();
            cc.setInstanceId(instance.getId());
            cc.setNodeId(node.getId());
            cc.setNodeName(node.getName());
            cc.setNodeRunId(runId);
            cc.setCcUserId(user.getId());
            cc.setCcUserName(support.userName(user));
            cc.setCcType(1);
            cc.setIsRead(0);
            cc.setCcTime(LocalDateTime.now());
            cc.setCreateTime(LocalDateTime.now());
            try {
                ccMapper.insert(cc);
            } catch (DuplicateKeyException ignored) {
                continue;
            }
            messageService.send(instance.getId(), null, cc.getId(), WfConstants.MSG_CC,
                    "抄送给你", instance.getTitle(), instance.getStarterId(), instance.getStarterName(),
                    user.getId(), support.userName(user), "cc:" + cc.getId());
        }
    }

    private void recordAutoNode(WfInstance instance, ProcessNode node, String branchId) {
        WfNodeInstance nodeInstance = new WfNodeInstance();
        nodeInstance.setInstanceId(instance.getId());
        nodeInstance.setNodeRunId("RUN" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        nodeInstance.setNodeId(node.getId());
        nodeInstance.setNodeName(node.getName());
        nodeInstance.setNodeType(node.getType());
        nodeInstance.setBranchId(branchId);
        nodeInstance.setExecutionNo(nextExecution(instance.getId(), node.getId()));
        nodeInstance.setTotalCount(0);
        nodeInstance.setApprovedCount(0);
        nodeInstance.setRejectedCount(0);
        nodeInstance.setRequiredCount(0);
        nodeInstance.setStatus(WfConstants.NODE_PASSED);
        nodeInstance.setStartTime(LocalDateTime.now());
        nodeInstance.setEndTime(LocalDateTime.now());
        nodeInstance.setLockVersion(0);
        nodeMapper.insert(nodeInstance);
    }

    private int nextExecution(Long instanceId, String nodeId) {
        Long count = nodeMapper.selectCount(new LambdaQueryWrapper<WfNodeInstance>()
                .eq(WfNodeInstance::getInstanceId, instanceId)
                .eq(WfNodeInstance::getNodeId, nodeId));
        return count == null ? 1 : count.intValue() + 1;
    }

    public boolean forbidSelfApprove(WfDefinitionVersion version) {
        if (version == null || !StringUtils.hasText(version.getAdvancedConfig())) {
            return WfConstants.BIZ_ROLE_APPLY.equals(version == null ? null : version.getBusinessType());
        }
        Map<String, Object> config = wfJson.readMap(version.getAdvancedConfig());
        Object flag = config.get("forbidSelfApprove");
        if (flag == null) {
            return WfConstants.BIZ_ROLE_APPLY.equals(version.getBusinessType());
        }
        return Boolean.TRUE.equals(flag) || "true".equalsIgnoreCase(String.valueOf(flag));
    }

    public boolean nodePassed(WfNodeInstance node, WfTask task) {
        Long openSigns = signGroupMapper.selectCount(new LambdaQueryWrapper<WfSignGroup>()
                .eq(WfSignGroup::getNodeRunId, task.getNodeRunId())
                .eq(WfSignGroup::getStatus, 0));
        if (openSigns != null && openSigns > 0) {
            return false;
        }
        int mode = task.getApprovalMode() == null ? WfConstants.MODE_OR : task.getApprovalMode();
        if (mode == WfConstants.MODE_OR) {
            return true;
        }
        if (mode == WfConstants.MODE_SEQ) {
            Long waiting = taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                    .eq(WfTask::getNodeRunId, task.getNodeRunId())
                    .in(WfTask::getStatus, WfConstants.TASK_WAITING, WfConstants.TASK_PENDING));
            return waiting == null || waiting == 0;
        }
        Long pending = taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getNodeRunId, task.getNodeRunId())
                .in(WfTask::getStatus, WfConstants.TASK_WAITING, WfConstants.TASK_PENDING, WfConstants.TASK_SUSPENDED)
                .and(w -> w.isNull(WfTask::getTaskType).or().eq(WfTask::getTaskType, WfConstants.TASK_TYPE_APPROVE)));
        return pending == null || pending == 0;
    }

    public void activateNext(WfTask current) {
        WfTask next = taskMapper.selectOne(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getNodeRunId, current.getNodeRunId())
                .eq(WfTask::getStatus, WfConstants.TASK_WAITING)
                .orderByAsc(WfTask::getSequenceNo)
                .last("LIMIT 1"));
        if (next == null) {
            return;
        }
        next.setStatus(WfConstants.TASK_PENDING);
        next.setReceiveTime(LocalDateTime.now());
        WfInstance currentInstance = instanceMapper.selectById(current.getInstanceId());
        WfDefinitionVersion version = currentInstance == null ? null : versionMapper.selectById(currentInstance.getDefinitionVersionId());
        if (version != null) {
            support.applyDue(next, graphParser.parse(version.getProcessConfig()).require(next.getNodeId()));
        }
        UpdateUtils.requireUpdated(taskMapper.updateById(next));
        WfInstance instance = instanceMapper.selectById(current.getInstanceId());
        messageService.send(instance.getId(), next.getId(), null, WfConstants.MSG_TODO,
                "待你审批", instance.getTitle(), instance.getStarterId(), instance.getStarterName(),
                next.getAssigneeId(), next.getAssigneeName(), "todo:" + next.getId());
    }

    public void rejectSignGroup(WfTask task) {
        if (task.getSignGroupId() == null) {
            return;
        }
        WfSignGroup group = signGroupMapper.selectById(task.getSignGroupId());
        if (group != null) {
            group.setStatus(2);
            UpdateUtils.requireUpdated(signGroupMapper.updateById(group));
        }
    }

    public void finishSignIfReady(WfInstance instance, WfTask task, WfDefinitionVersion version, String req) {
        if (task.getSignGroupId() == null) {
            return;
        }
        Long pending = taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getSignGroupId, task.getSignGroupId())
                .eq(WfTask::getStatus, WfConstants.TASK_PENDING));
        if (pending != null && pending > 0) {
            return;
        }
        WfSignGroup group = signGroupMapper.selectById(task.getSignGroupId());
        if (group == null) {
            return;
        }
        group.setStatus(1);
        UpdateUtils.requireUpdated(signGroupMapper.updateById(group));
        WfTask parent = taskMapper.selectById(group.getParentTaskId());
        if (parent == null) {
            return;
        }
        if ("before".equals(group.getSignType())) {
            parent.setStatus(WfConstants.TASK_PENDING);
            parent.setReceiveTime(LocalDateTime.now());
            UpdateUtils.requireUpdated(taskMapper.updateById(parent));
            messageService.send(instance.getId(), parent.getId(), null, WfConstants.MSG_TODO,
                    "待你审批", instance.getTitle(), instance.getStarterId(), instance.getStarterName(),
                    parent.getAssigneeId(), parent.getAssigneeName(), "todo:" + parent.getId() + ":resume");
            return;
        }
        parent.setStatus(WfConstants.TASK_DONE);
        parent.setResult(WfConstants.RESULT_APPROVE);
        parent.setHandleTime(LocalDateTime.now());
        UpdateUtils.requireUpdated(taskMapper.updateById(parent));
        WfNodeInstance node = nodeMapper.selectOne(new LambdaQueryWrapper<WfNodeInstance>()
                .eq(WfNodeInstance::getNodeRunId, parent.getNodeRunId()).last("LIMIT 1"));
        if (node != null) {
            node.setApprovedCount(support.nvl(node.getApprovedCount()) + 1);
            UpdateUtils.requireUpdated(nodeMapper.updateById(node));
        }
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        ProcessNode processNode = graph.require(parent.getNodeId());
        if (nodePassed(node, parent)) {
            if (node != null) {
                support.closeNode(node, WfConstants.NODE_PASSED);
            }
            if (parent.getApprovalMode() != null && parent.getApprovalMode() == WfConstants.MODE_OR) {
                support.cancelOpenTasksOfRun(parent.getNodeRunId(), "或签已通过");
            }
            enter(instance, graph, processNode.getNext(), version, req);
        } else if (parent.getApprovalMode() != null && parent.getApprovalMode() == WfConstants.MODE_SEQ) {
            activateNext(parent);
        }
    }

    private SysUser applyDelegation(SysUser user, ProcessNode node, WfInstance instance) {
        if (Boolean.FALSE.equals(node.getAllowDelegate())) {
            return user;
        }
        WfDelegation delegation = delegationService.match(user.getId(), instance.getProcessKey());
        if (delegation == null) {
            return user;
        }
        SysUser target = userMapper.selectById(delegation.getToUserId());
        if (target == null || !Constants.STATUS_NORMAL.equals(target.getStatus())) {
            return user;
        }
        if (target.getId().equals(instance.getStarterId())) {
            return user;
        }
        return target;
    }

    private int modeOf(String mode) {
        if ("and".equalsIgnoreCase(mode)) {
            return WfConstants.MODE_AND;
        }
        if ("seq".equalsIgnoreCase(mode)) {
            return WfConstants.MODE_SEQ;
        }
        return WfConstants.MODE_OR;
    }

    private int assigneeTypeOf(String type) {
        if ("role".equals(type)) {
            return WfConstants.ASSIGNEE_ROLE;
        }
        if ("user".equals(type) || type == null) {
            return WfConstants.ASSIGNEE_USER;
        }
        return WfConstants.ASSIGNEE_DEPT;
    }
}
