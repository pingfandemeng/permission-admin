package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.UpdateUtils;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.dto.WfActionDTO;
import com.example.permission.modules.workflow.engine.ProcessGraph;
import com.example.permission.modules.workflow.engine.ProcessGraphParser;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.entity.WfDelegation;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfIncident;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfNodeInstance;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.mapper.WfDefinitionVersionMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfNodeInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfTaskMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.example.permission.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 审批任务动作：同意、拒绝、撤回、终止、催办、异常重试
 */
@Service
@RequiredArgsConstructor
public class WfTaskActionService {

    private final WfEngineSupport support;
    private final WfFlowEngine flowEngine;
    private final WfDefinitionVersionMapper versionMapper;
    private final WfInstanceMapper instanceMapper;
    private final WfTaskMapper taskMapper;
    private final WfNodeInstanceMapper nodeMapper;
    private final WfDelegationService delegationService;
    private final WfMessageService messageService;
    private final WfEventService eventService;
    private final WfIncidentService incidentService;
    private final ProcessGraphParser graphParser;
    private final WfJson wfJson;
    private final FieldPolicyService fieldPolicyService;
    private final FormSchemaValidator formSchemaValidator;

    @Transactional(rollbackFor = Exception.class)
    public void approve(Long taskId, WfActionDTO dto) {
        handle(taskId, dto, true);
    }

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long taskId, WfActionDTO dto) {
        if (dto == null || !StringUtils.hasText(dto.getOpinion())) {
            throw new ServiceException("拒绝时必须填写审批意见");
        }
        handle(taskId, dto, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long instanceId, WfActionDTO dto) {
        LoginUser login = support.requireLogin();
        WfInstance instance = support.lockRunning(instanceId);
        if (!login.getUserId().equals(instance.getStarterId())) {
            throw new ServiceException(403, "只能撤回自己发起的申请");
        }
        Long handled = taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .eq(WfTask::getStatus, WfConstants.TASK_DONE));
        if (handled != null && handled > 0) {
            throw new ServiceException("已有审批人处理，不能撤回");
        }
        support.cancelOpenTasks(instanceId, "发起人撤回");
        support.finish(instance, WfConstants.INST_WITHDRAWN, "发起人撤回");
        support.writeHistory(instance, null, null, "WITHDRAW", login, null,
                dto == null ? null : dto.getReason(), support.requestId(dto), 1, null);
        messageService.send(instance.getId(), null, null, WfConstants.MSG_WITHDRAWN,
                "申请已撤回", instance.getTitle(), login.getUserId(), support.displayName(login),
                instance.getStarterId(), instance.getStarterName(), "withdraw:" + instance.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void terminate(Long instanceId, WfActionDTO dto) {
        LoginUser login = support.requireLogin();
        if (dto == null || !StringUtils.hasText(dto.getReason())) {
            throw new ServiceException("终止流程必须填写原因");
        }
        WfInstance instance = instanceMapper.selectForUpdate(instanceId);
        if (instance == null) {
            throw new ServiceException("流程实例不存在");
        }
        if (instance.getStatus() == null || (instance.getStatus() != WfConstants.INST_RUNNING && instance.getStatus() != WfConstants.INST_ERROR)) {
            throw new ServiceException("当前状态不能终止");
        }
        support.cancelOpenTasks(instanceId, "管理员终止");
        support.finish(instance, WfConstants.INST_TERMINATED, dto.getReason().trim());
        support.writeHistory(instance, null, null, "TERMINATE", login, null, dto.getReason().trim(),
                support.requestId(dto), 1, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void urge(Long instanceId, WfActionDTO dto) {
        LoginUser login = support.requireLogin();
        WfInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null) {
            throw new ServiceException("流程实例不存在");
        }
        boolean admin = login.getPermissions() != null && (login.getPermissions().contains(Constants.ALL_PERMISSION)
                || login.getPermissions().contains("workflow:instance:query"));
        if (!login.getUserId().equals(instance.getStarterId()) && !admin) {
            throw new ServiceException(403, "只能催办自己发起的申请");
        }
        if (instance.getStatus() == null || instance.getStatus() != WfConstants.INST_RUNNING) {
            throw new ServiceException("当前流程不能催办");
        }
        List<WfTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .eq(WfTask::getStatus, WfConstants.TASK_PENDING));
        LocalDateTime now = LocalDateTime.now();
        for (WfTask task : tasks) {
            if (task.getLastUrgeTime() != null && task.getLastUrgeTime().plusMinutes(30).isAfter(now)) {
                throw new ServiceException("催办过于频繁，请稍后再试");
            }
            if (task.getUrgeCount() != null && task.getUrgeCount() >= 3
                    && task.getLastUrgeTime() != null && task.getLastUrgeTime().toLocalDate().equals(now.toLocalDate())) {
                throw new ServiceException("今日催办次数已达上限");
            }
            task.setUrgeCount((task.getUrgeCount() == null ? 0 : task.getUrgeCount()) + 1);
            task.setLastUrgeTime(now);
            UpdateUtils.requireUpdated(taskMapper.updateById(task));
            messageService.send(instance.getId(), task.getId(), null, WfConstants.MSG_URGE,
                    "请尽快审批", instance.getTitle(), login.getUserId(), support.displayName(login),
                    task.getAssigneeId(), task.getAssigneeName(),
                    "urge:" + task.getId() + ":" + (dto != null && StringUtils.hasText(dto.getRequestId()) ? dto.getRequestId() : now.toString()));
        }
        support.writeHistory(instance, null, null, "URGE", login, null, dto == null ? null : dto.getReason(),
                support.requestId(dto), 1, null);
    }

    public void retryIncident(Long incidentId) {
        WfIncident incident = incidentService.require(incidentId);
        WfInstance instance = instanceMapper.selectById(incident.getInstanceId());
        if (instance == null) {
            throw new ServiceException("流程实例不存在");
        }
        if (incident.getEventId() != null) {
            eventService.execute(incident.getEventId());
            incidentService.close(incidentId, "已重试业务事件");
            return;
        }
        if (instance.getStatus() != null && instance.getStatus() == WfConstants.INST_ERROR) {
            WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
            ProcessGraph graph = graphParser.parse(version.getProcessConfig());
            String nodeId = StringUtils.hasText(incident.getNodeId()) ? incident.getNodeId() : instance.getCurrentNodeId();
            if (!StringUtils.hasText(nodeId)) {
                nodeId = graph.getStart().getNext();
            }
            instance.setStatus(WfConstants.INST_RUNNING);
            UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
            flowEngine.enter(instance, graph, nodeId, version, "retry-" + incidentId);
            incidentService.close(incidentId, "已重新解析失败节点");
            return;
        }
        throw new ServiceException("当前异常不能自动重试");
    }

    private void handle(Long taskId, WfActionDTO dto, boolean pass) {
        LoginUser login = support.requireLogin();
        WfTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("审批任务不存在");
        }
        WfInstance instance = support.lockRunning(task.getInstanceId());
        task = taskMapper.selectById(taskId);
        if (task.getStatus() == null || task.getStatus() != WfConstants.TASK_PENDING) {
            throw new ServiceException("任务已处理或尚未轮到当前审批人");
        }
        if (!login.getUserId().equals(task.getAssigneeId())) {
            throw new ServiceException(403, "只能处理分配给自己的审批任务");
        }
        if (task.getDelegateId() != null) {
            WfDelegation delegation = delegationService.match(task.getOriginalAssigneeId(), instance.getProcessKey());
            if (delegation == null || !login.getUserId().equals(delegation.getToUserId())) {
                throw new ServiceException("委托已失效，不能继续办理");
            }
        }
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        if (flowEngine.forbidSelfApprove(version) && login.getUserId().equals(instance.getStarterId())) {
            throw new ServiceException("不能审批自己发起的申请");
        }
        if (pass && dto != null && dto.getFormPatch() != null && !dto.getFormPatch().isEmpty()) {
            applyFormPatch(instance, version, task, dto);
        }
        LocalDateTime now = LocalDateTime.now();
        task.setStatus(WfConstants.TASK_DONE);
        task.setResult(pass ? WfConstants.RESULT_APPROVE : WfConstants.RESULT_REJECT);
        task.setOpinion(dto == null ? null : dto.getOpinion());
        task.setOperatorId(login.getUserId());
        task.setOperatorName(support.displayName(login));
        task.setHandleTime(now);
        if (task.getReceiveTime() != null) {
            task.setDuration(Duration.between(task.getReceiveTime(), now).toMillis());
        }
        UpdateUtils.requireUpdated(taskMapper.updateById(task));

        WfNodeInstance node = nodeMapper.selectOne(new LambdaQueryWrapper<WfNodeInstance>()
                .eq(WfNodeInstance::getNodeRunId, task.getNodeRunId())
                .last("LIMIT 1"));
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        ProcessNode processNode = graph.require(task.getNodeId());
        String req = support.requestId(dto);
        if (!pass) {
            if (task.getTaskType() != null && task.getTaskType() == WfConstants.TASK_TYPE_SIGN) {
                flowEngine.rejectSignGroup(task);
            }
            if (node != null) {
                node.setRejectedCount(support.nvl(node.getRejectedCount()) + 1);
                support.closeNode(node, WfConstants.NODE_REJECTED);
            }
            support.cancelOpenTasks(instance.getId(), "审批拒绝");
            support.finish(instance, WfConstants.INST_REJECTED, task.getOpinion());
            support.writeHistory(instance, task, processNode, "REJECT", login, task.getOpinion(), null, req, 1, null);
            messageService.send(instance.getId(), task.getId(), null, WfConstants.MSG_REJECTED,
                    "申请被拒绝", instance.getTitle(), login.getUserId(), support.displayName(login),
                    instance.getStarterId(), instance.getStarterName(), "reject:" + instance.getId());
            return;
        }

        if (node != null) {
            node.setApprovedCount(support.nvl(node.getApprovedCount()) + 1);
            UpdateUtils.requireUpdated(nodeMapper.updateById(node));
        }
        support.writeHistory(instance, task, processNode, "APPROVE", login, task.getOpinion(), null, req, 1, null);
        if (task.getTaskType() != null && task.getTaskType() == WfConstants.TASK_TYPE_SIGN) {
            flowEngine.finishSignIfReady(instance, task, version, req);
            return;
        }
        boolean nodePassed = flowEngine.nodePassed(node, task);
        if (!nodePassed) {
            if (task.getApprovalMode() != null && task.getApprovalMode() == WfConstants.MODE_SEQ) {
                flowEngine.activateNext(task);
            }
            return;
        }
        if (node != null) {
            support.closeNode(node, WfConstants.NODE_PASSED);
        }
        if (task.getApprovalMode() != null && task.getApprovalMode() == WfConstants.MODE_OR) {
            support.cancelOpenTasksOfRun(task.getNodeRunId(), "或签已通过");
        }
        flowEngine.enter(instance, graph, processNode.getNext(), version, req);
    }

    private void applyFormPatch(WfInstance instance, WfDefinitionVersion version, WfTask task, WfActionDTO dto) {
        if (dto.getFormRevision() != null && instance.getFormRevision() != null
                && !dto.getFormRevision().equals(instance.getFormRevision())) {
            throw new ServiceException("表单已被他人更新，请刷新后重试");
        }
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        Map<String, String> access = fieldPolicyService.accessOf(graph, task.getNodeId(), false, false, false);
        Map<String, Object> current = wfJson.readMap(instance.getFormData());
        Map<String, Object> merged = fieldPolicyService.mergePatch(current, dto.getFormPatch(), access, version.getFormSnapshot());
        formSchemaValidator.validateSubmit(version.getFormSnapshot(), dto.getFormPatch(), access, false);
        formSchemaValidator.validateSubmit(version.getFormSnapshot(), merged, null, true);
        int nextRev = (instance.getFormRevision() == null ? 0 : instance.getFormRevision()) + 1;
        instance.setFormData(wfJson.write(merged));
        instance.setFormRevision(nextRev);
        UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
        support.saveRevision(instance, nextRev, task.getNodeRunId(), task.getAssigneeId(), merged, dto.getFormPatch().keySet());
    }
}
