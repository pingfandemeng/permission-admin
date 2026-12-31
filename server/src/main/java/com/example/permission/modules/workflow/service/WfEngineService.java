package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.dto.WfActionDTO;
import com.example.permission.modules.workflow.dto.WfStartDTO;
import com.example.permission.modules.workflow.engine.ConditionEvaluator;
import com.example.permission.modules.workflow.engine.ProcessBranch;
import com.example.permission.modules.workflow.engine.ProcessGraph;
import com.example.permission.modules.workflow.engine.ProcessGraphParser;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.entity.WfCc;
import com.example.permission.modules.workflow.entity.WfDefinition;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfNodeInstance;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.entity.WfTaskHistory;
import com.example.permission.modules.workflow.mapper.WfCcMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionVersionMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfNodeInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfSupportMapper;
import com.example.permission.modules.workflow.mapper.WfTaskHistoryMapper;
import com.example.permission.modules.workflow.mapper.WfTaskMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WfEngineService {

    private final WfDefinitionMapper definitionMapper;
    private final WfDefinitionVersionMapper versionMapper;
    private final WfInstanceMapper instanceMapper;
    private final WfNodeInstanceMapper nodeMapper;
    private final WfTaskMapper taskMapper;
    private final WfTaskHistoryMapper historyMapper;
    private final WfCcMapper ccMapper;
    private final WfSupportMapper supportMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final ProcessGraphParser graphParser;
    private final ConditionEvaluator conditionEvaluator;
    private final WfJson wfJson;
    private final WfMessageService messageService;
    private final WfEventService eventService;
    private final RoleApplyService roleApplyService;
    private final StringRedisTemplate redisTemplate;
    private final AssigneeResolver assigneeResolver;
    private final com.example.permission.modules.system.org.service.OrgService orgService;
    private final com.example.permission.modules.system.org.mapper.DeptMapper deptMapper;
    private final FormSchemaValidator formSchemaValidator;
    private final FieldPolicyService fieldPolicyService;
    private final WfIncidentService incidentService;
    private final WfDelegationService delegationService;
    private final com.example.permission.modules.workflow.mapper.WfSignGroupMapper signGroupMapper;
    private final com.example.permission.modules.workflow.mapper.WfFormRevisionMapper formRevisionMapper;

    @Transactional(rollbackFor = Exception.class)
    public Long start(WfStartDTO dto) {
        LoginUser login = requireLogin();
        String requestId = StringUtils.hasText(dto.getRequestId()) ? dto.getRequestId().trim() : UUID.randomUUID().toString().replace("-", "");
        WfInstance existed = instanceMapper.selectOne(new LambdaQueryWrapper<WfInstance>()
                .eq(WfInstance::getStarterId, login.getUserId())
                .eq(WfInstance::getRequestId, requestId)
                .last("LIMIT 1"));
        if (existed != null) {
            return existed.getId();
        }
        WfDefinition definition = definitionMapper.selectById(dto.getDefinitionId());
        if (definition == null || !Constants.STATUS_NORMAL.equals(definition.getStatus())
                || definition.getCurrentVersionId() == null) {
            throw new ServiceException("流程不存在、已停用或尚未发布");
        }
        WfDefinitionVersion version = versionMapper.selectById(definition.getCurrentVersionId());
        if (version == null) {
            throw new ServiceException("流程发布版本不存在");
        }
        checkStartScope(version, login);
        if (dto.getDefinitionVersionId() != null && !dto.getDefinitionVersionId().equals(version.getId())) {
            throw new ServiceException("流程已发布新版本，请刷新后重新填写");
        }
        Map<String, Object> formData = dto.getFormData() == null ? new HashMap<String, Object>() : new HashMap<String, Object>(dto.getFormData());
        if (WfConstants.BIZ_ROLE_APPLY.equals(version.getBusinessType())) {
            formData = roleApplyService.validateAndEnrich(formData);
        }
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        if (!WfConstants.BIZ_ROLE_APPLY.equals(version.getBusinessType()) && StringUtils.hasText(version.getFormSnapshot())) {
            Map<String, String> access = fieldPolicyService.accessOf(graph, graph.getStart().getId(), true, false, false);
            if (access == null || access.isEmpty()) {
                access = formSchemaValidator.startAccess(version.getFormSnapshot());
            }
            formSchemaValidator.validateSubmit(version.getFormSnapshot(), formData, access, true);
        }
        LocalDateTime now = LocalDateTime.now();
        WfInstance instance = new WfInstance();
        instance.setInstanceNo(nextNo("WF"));
        instance.setDefinitionId(definition.getId());
        instance.setDefinitionVersionId(version.getId());
        instance.setProcessKey(version.getProcessKey());
        instance.setProcessName(version.getProcessName());
        instance.setVersionNo(version.getVersionNo());
        instance.setTitle(StringUtils.hasText(dto.getTitle()) ? dto.getTitle().trim() : defaultTitle(login, version, formData));
        instance.setSummary(buildSummary(formData));
        instance.setBusinessType(version.getBusinessType());
        instance.setFormData(wfJson.write(formData));
        instance.setStarterId(login.getUserId());
        instance.setStarterName(displayName(login));
        com.example.permission.modules.system.org.vo.UserOrgVO org = orgService.userOrg(login.getUserId());
        instance.setStarterDeptId(org.getDeptId());
        instance.setStarterDeptName(org.getDeptName());
        instance.setFormRevision(1);
        instance.setStatus(WfConstants.INST_RUNNING);
        instance.setPriority(dto.getPriority() == null ? 0 : dto.getPriority());
        instance.setBusinessStatus(WfConstants.BIZ_NONE);
        instance.setSubmitCount(1);
        instance.setRequestId(requestId);
        instance.setStartTime(now);
        instance.setLockVersion(0);
        try {
            instanceMapper.insert(instance);
        } catch (DuplicateKeyException e) {
            WfInstance again = instanceMapper.selectOne(new LambdaQueryWrapper<WfInstance>()
                    .eq(WfInstance::getStarterId, login.getUserId())
                    .eq(WfInstance::getRequestId, requestId)
                    .last("LIMIT 1"));
            if (again != null) {
                return again.getId();
            }
            throw e;
        }
        writeHistory(instance, null, graph.getStart(), "START", login, null, "发起申请", requestId, 1, formData);
        saveRevision(instance, 1, null, login.getUserId(), formData, null);
        enter(instance, graph, graph.getStart().getNext(), version, requestId);
        return instance.getId();
    }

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
        LoginUser login = requireLogin();
        WfInstance instance = lockRunning(instanceId);
        if (!login.getUserId().equals(instance.getStarterId())) {
            throw new ServiceException(403, "只能撤回自己发起的申请");
        }
        Long handled = taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .eq(WfTask::getStatus, WfConstants.TASK_DONE));
        if (handled != null && handled > 0) {
            throw new ServiceException("已有审批人处理，不能撤回");
        }
        cancelOpenTasks(instanceId, "发起人撤回");
        finish(instance, WfConstants.INST_WITHDRAWN, "发起人撤回");
        writeHistory(instance, null, null, "WITHDRAW", login, null,
                dto == null ? null : dto.getReason(), requestId(dto), 1, null);
        messageService.send(instance.getId(), null, null, WfConstants.MSG_WITHDRAWN,
                "申请已撤回", instance.getTitle(), login.getUserId(), displayName(login),
                instance.getStarterId(), instance.getStarterName(), "withdraw:" + instance.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void terminate(Long instanceId, WfActionDTO dto) {
        LoginUser login = requireLogin();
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
        cancelOpenTasks(instanceId, "管理员终止");
        finish(instance, WfConstants.INST_TERMINATED, dto.getReason().trim());
        writeHistory(instance, null, null, "TERMINATE", login, null, dto.getReason().trim(), requestId(dto), 1, null);
    }

    private void handle(Long taskId, WfActionDTO dto, boolean pass) {
        LoginUser login = requireLogin();
        WfTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("审批任务不存在");
        }
        WfInstance instance = lockRunning(task.getInstanceId());
        task = taskMapper.selectById(taskId);
        if (task.getStatus() == null || task.getStatus() != WfConstants.TASK_PENDING) {
            throw new ServiceException("任务已处理或尚未轮到当前审批人");
        }
        if (!login.getUserId().equals(task.getAssigneeId())) {
            throw new ServiceException(403, "只能处理分配给自己的审批任务");
        }
        if (task.getDelegateId() != null) {
            com.example.permission.modules.workflow.entity.WfDelegation delegation =
                    delegationService.match(task.getOriginalAssigneeId(), instance.getProcessKey());
            if (delegation == null || !login.getUserId().equals(delegation.getToUserId())) {
                throw new ServiceException("委托已失效，不能继续办理");
            }
        }
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        if (forbidSelfApprove(version) && login.getUserId().equals(instance.getStarterId())) {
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
        task.setOperatorName(displayName(login));
        task.setHandleTime(now);
        if (task.getReceiveTime() != null) {
            task.setDuration(Duration.between(task.getReceiveTime(), now).toMillis());
        }
        taskMapper.updateById(task);

        WfNodeInstance node = nodeMapper.selectOne(new LambdaQueryWrapper<WfNodeInstance>()
                .eq(WfNodeInstance::getNodeRunId, task.getNodeRunId())
                .last("LIMIT 1"));
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        ProcessNode processNode = graph.require(task.getNodeId());
        String req = requestId(dto);
        if (!pass) {
            if (task.getTaskType() != null && task.getTaskType() == WfConstants.TASK_TYPE_SIGN) {
                rejectSignGroup(task);
            }
            if (node != null) {
                node.setRejectedCount(nvl(node.getRejectedCount()) + 1);
                closeNode(node, WfConstants.NODE_REJECTED);
            }
            cancelOpenTasks(instance.getId(), "审批拒绝");
            finish(instance, WfConstants.INST_REJECTED, task.getOpinion());
            writeHistory(instance, task, processNode, "REJECT", login, task.getOpinion(), null, req, 1, null);
            messageService.send(instance.getId(), task.getId(), null, WfConstants.MSG_REJECTED,
                    "申请被拒绝", instance.getTitle(), login.getUserId(), displayName(login),
                    instance.getStarterId(), instance.getStarterName(), "reject:" + instance.getId());
            return;
        }

        if (node != null) {
            node.setApprovedCount(nvl(node.getApprovedCount()) + 1);
            nodeMapper.updateById(node);
        }
        writeHistory(instance, task, processNode, "APPROVE", login, task.getOpinion(), null, req, 1, null);
        if (task.getTaskType() != null && task.getTaskType() == WfConstants.TASK_TYPE_SIGN) {
            finishSignIfReady(instance, task, version, req);
            return;
        }
        boolean nodePassed = nodePassed(node, task);
        if (!nodePassed) {
            if (task.getApprovalMode() != null && task.getApprovalMode() == WfConstants.MODE_SEQ) {
                activateNext(task);
            }
            return;
        }
        if (node != null) {
            closeNode(node, WfConstants.NODE_PASSED);
        }
        if (task.getApprovalMode() != null && task.getApprovalMode() == WfConstants.MODE_OR) {
            cancelOpenTasksOfRun(task.getNodeRunId(), "或签已通过");
        }
        enter(instance, graph, processNode.getNext(), version, req);
    }

    private boolean nodePassed(WfNodeInstance node, WfTask task) {
        Long openSigns = signGroupMapper.selectCount(new LambdaQueryWrapper<com.example.permission.modules.workflow.entity.WfSignGroup>()
                .eq(com.example.permission.modules.workflow.entity.WfSignGroup::getNodeRunId, task.getNodeRunId())
                .eq(com.example.permission.modules.workflow.entity.WfSignGroup::getStatus, 0));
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

    private void activateNext(WfTask current) {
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
        WfDefinitionVersion version = versionMapper.selectById(instanceMapper.selectById(current.getInstanceId()).getDefinitionVersionId());
        if (version != null) {
            applyDue(next, graphParser.parse(version.getProcessConfig()).require(next.getNodeId()));
        }
        taskMapper.updateById(next);
        WfInstance instance = instanceMapper.selectById(current.getInstanceId());
        messageService.send(instance.getId(), next.getId(), null, WfConstants.MSG_TODO,
                "待你审批", instance.getTitle(), instance.getStarterId(), instance.getStarterName(),
                next.getAssigneeId(), next.getAssigneeName(), "todo:" + next.getId());
    }

    private void enter(WfInstance instance, ProcessGraph graph, String nodeId, WfDefinitionVersion version, String requestId) {
        int guard = 0;
        String current = nodeId;
        while (current != null && guard++ < 50) {
            ProcessNode node = graph.require(current);
            if ("end".equals(node.getType())) {
                finish(instance, WfConstants.INST_APPROVED, "审批通过");
                writeHistory(instance, null, node, "FINISH", null, null, "流程结束", "finish-" + instance.getId(), 1, null);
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
                    hang(instance, "条件节点没有可走的分支");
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
            hang(instance, "不支持的节点类型");
            return;
        }
        hang(instance, "流程流转超过最大步数");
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
            hang(instance, "节点「" + node.getName() + "」没有可用审批人");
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
            task.setTaskNo(nextNo("TK"));
            task.setInstanceId(instance.getId());
            task.setNodeId(node.getId());
            task.setNodeName(node.getName());
            task.setNodeRunId(runId);
            task.setTaskType(1);
            task.setApprovalMode(mode);
            SysUser actual = applyDelegation(user, node, instance);
            task.setAssigneeType(assigneeTypeOf(node.getAssigneeType()));
            task.setAssigneeId(actual.getId());
            task.setAssigneeName(userName(actual));
            task.setOriginalAssigneeId(user.getId());
            task.setOriginalAssigneeName(userName(user));
            if (!actual.getId().equals(user.getId())) {
                com.example.permission.modules.workflow.entity.WfDelegation matched =
                        delegationService.match(user.getId(), instance.getProcessKey());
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
                applyDue(task, node);
            }
            task.setUrgeCount(0);
            task.setLockVersion(0);
            taskMapper.insert(task);
            if (active) {
                messageService.send(instance.getId(), task.getId(), null, WfConstants.MSG_TODO,
                        "待你审批", instance.getTitle(), instance.getStarterId(), instance.getStarterName(),
                        actual.getId(), userName(actual), "todo:" + task.getId());
            }
            slot++;
        }
        instance.setCurrentNodeId(node.getId());
        instance.setCurrentNodeName(node.getName());
        instance.setCurrentNodeRunId(runId);
        instance.setStatus(WfConstants.INST_RUNNING);
        instance.setErrorMsg(null);
        instanceMapper.updateById(instance);
    }

    private List<SysUser> resolveAssignees(ProcessNode node) {
        Map<Long, SysUser> map = new LinkedHashMap<Long, SysUser>();
        if ("role".equals(node.getAssigneeType())) {
            List<SysUser> users = supportMapper.selectEnabledUsersByRoleIds(node.getAssigneeIds());
            if (users != null) {
                for (SysUser user : users) {
                    map.put(user.getId(), user);
                }
            }
        } else if (node.getAssigneeIds() != null) {
            for (Long userId : node.getAssigneeIds()) {
                SysUser user = userMapper.selectById(userId);
                if (user != null && Constants.STATUS_NORMAL.equals(user.getStatus())) {
                    map.put(user.getId(), user);
                }
            }
        }
        return new ArrayList<SysUser>(map.values());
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
            cc.setCcUserName(userName(user));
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
                    user.getId(), userName(user), "cc:" + cc.getId());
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

    private void checkStartScope(WfDefinitionVersion version, LoginUser login) {
        int scope = version.getStartScope() == null ? WfConstants.SCOPE_ALL : version.getStartScope();
        if (scope == WfConstants.SCOPE_ALL) {
            return;
        }
        Map<String, Object> config = wfJson.readMap(version.getStartScopeConfig());
        if (scope == WfConstants.SCOPE_USER) {
            if (!containsId(config.get("userIds"), login.getUserId())) {
                throw new ServiceException(403, "你不在该流程的发起范围内");
            }
            return;
        }
        if (scope == WfConstants.SCOPE_ROLE) {
            List<Long> roleIds = roleMapper.selectRoleIdsByUserId(login.getUserId());
            Object raw = config.get("roleIds");
            if (roleIds != null && raw instanceof List) {
                for (Long roleId : roleIds) {
                    if (containsId(raw, roleId)) {
                        return;
                    }
                }
            }
            throw new ServiceException(403, "你不在该流程的发起范围内");
        }
    }

    private boolean containsId(Object raw, Long id) {
        if (!(raw instanceof List) || id == null) {
            return false;
        }
        for (Object item : (List<?>) raw) {
            if (item != null && id.toString().equals(String.valueOf(item))) {
                return true;
            }
        }
        return false;
    }

    private boolean forbidSelfApprove(WfDefinitionVersion version) {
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

    private WfInstance lockRunning(Long instanceId) {
        WfInstance instance = instanceMapper.selectForUpdate(instanceId);
        if (instance == null) {
            throw new ServiceException("流程实例不存在");
        }
        if (instance.getStatus() == null || instance.getStatus() != WfConstants.INST_RUNNING) {
            throw new ServiceException("流程已结束或当前不可处理");
        }
        return instance;
    }

    private void cancelOpenTasks(Long instanceId, String reason) {
        List<WfTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .in(WfTask::getStatus, WfConstants.TASK_WAITING, WfConstants.TASK_PENDING));
        for (WfTask task : tasks) {
            task.setStatus(WfConstants.TASK_CANCELLED);
            task.setCancelReason(reason);
            taskMapper.updateById(task);
        }
    }

    private void cancelOpenTasksOfRun(String runId, String reason) {
        List<WfTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getNodeRunId, runId)
                .in(WfTask::getStatus, WfConstants.TASK_WAITING, WfConstants.TASK_PENDING));
        for (WfTask task : tasks) {
            task.setStatus(WfConstants.TASK_CANCELLED);
            task.setCancelReason(reason);
            taskMapper.updateById(task);
        }
    }

    private void closeNode(WfNodeInstance node, int status) {
        node.setStatus(status);
        node.setEndTime(LocalDateTime.now());
        if (node.getStartTime() != null) {
            node.setDuration(Duration.between(node.getStartTime(), node.getEndTime()).toMillis());
        }
        nodeMapper.updateById(node);
    }

    private void finish(WfInstance instance, int status, String reason) {
        LocalDateTime now = LocalDateTime.now();
        Long duration = instance.getStartTime() == null ? null : Duration.between(instance.getStartTime(), now).toMillis();
        instance.setStatus(status);
        instance.setEndTime(now);
        instance.setEndReason(reason);
        instance.setCurrentNodeId(null);
        instance.setCurrentNodeName(null);
        instance.setCurrentNodeRunId(null);
        instance.setDuration(duration);
        // updateById 默认忽略 null，结束时必须显式清空当前节点
        instanceMapper.update(null, new LambdaUpdateWrapper<WfInstance>()
                .eq(WfInstance::getId, instance.getId())
                .set(WfInstance::getStatus, status)
                .set(WfInstance::getEndTime, now)
                .set(WfInstance::getEndReason, reason)
                .set(WfInstance::getDuration, duration)
                .set(WfInstance::getCurrentNodeId, null)
                .set(WfInstance::getCurrentNodeName, null)
                .set(WfInstance::getCurrentNodeRunId, null)
                .set(WfInstance::getBusinessStatus, instance.getBusinessStatus()));
    }

    private void hang(WfInstance instance, String message) {
        instance.setStatus(WfConstants.INST_ERROR);
        instance.setErrorMsg(message);
        instanceMapper.updateById(instance);
        writeHistory(instance, null, null, "ERROR", null, null, message, "error-" + instance.getId() + "-" + System.currentTimeMillis(), 1, null);
        incidentService.open(instance, "ENGINE", instance.getTitle(), message, instance.getCurrentNodeId(), null, null);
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
        instanceMapper.updateById(instance);
        saveRevision(instance, nextRev, task.getNodeRunId(), task.getAssigneeId(), merged, dto.getFormPatch().keySet());
    }

    private void saveRevision(WfInstance instance, int rev, String runId, Long userId, Map<String, Object> form, java.util.Collection<String> changed) {
        com.example.permission.modules.workflow.entity.WfFormRevision row = new com.example.permission.modules.workflow.entity.WfFormRevision();
        row.setInstanceId(instance.getId());
        row.setRevisionNo(rev);
        row.setNodeRunId(runId);
        row.setSubmitterId(userId);
        row.setFormData(wfJson.write(form));
        row.setChangedKeys(changed == null ? null : wfJson.write(changed));
        row.setCreateTime(LocalDateTime.now());
        formRevisionMapper.insert(row);
    }

    private SysUser applyDelegation(SysUser user, ProcessNode node, WfInstance instance) {
        if (Boolean.FALSE.equals(node.getAllowDelegate())) {
            return user;
        }
        com.example.permission.modules.workflow.entity.WfDelegation delegation =
                delegationService.match(user.getId(), instance.getProcessKey());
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

    private void applyDue(WfTask task, ProcessNode node) {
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

    private int assigneeTypeOf(String type) {
        if ("role".equals(type)) {
            return WfConstants.ASSIGNEE_ROLE;
        }
        if ("user".equals(type) || type == null) {
            return WfConstants.ASSIGNEE_USER;
        }
        return WfConstants.ASSIGNEE_DEPT;
    }

    private void rejectSignGroup(WfTask task) {
        if (task.getSignGroupId() == null) {
            return;
        }
        com.example.permission.modules.workflow.entity.WfSignGroup group = signGroupMapper.selectById(task.getSignGroupId());
        if (group != null) {
            group.setStatus(2);
            signGroupMapper.updateById(group);
        }
    }

    private void finishSignIfReady(WfInstance instance, WfTask task, WfDefinitionVersion version, String req) {
        if (task.getSignGroupId() == null) {
            return;
        }
        Long pending = taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getSignGroupId, task.getSignGroupId())
                .eq(WfTask::getStatus, WfConstants.TASK_PENDING));
        if (pending != null && pending > 0) {
            return;
        }
        com.example.permission.modules.workflow.entity.WfSignGroup group = signGroupMapper.selectById(task.getSignGroupId());
        if (group == null) {
            return;
        }
        group.setStatus(1);
        signGroupMapper.updateById(group);
        WfTask parent = taskMapper.selectById(group.getParentTaskId());
        if (parent == null) {
            return;
        }
        if ("before".equals(group.getSignType())) {
            parent.setStatus(WfConstants.TASK_PENDING);
            parent.setReceiveTime(LocalDateTime.now());
            taskMapper.updateById(parent);
            messageService.send(instance.getId(), parent.getId(), null, WfConstants.MSG_TODO,
                    "待你审批", instance.getTitle(), instance.getStarterId(), instance.getStarterName(),
                    parent.getAssigneeId(), parent.getAssigneeName(), "todo:" + parent.getId() + ":resume");
            return;
        }
        parent.setStatus(WfConstants.TASK_DONE);
        parent.setResult(WfConstants.RESULT_APPROVE);
        parent.setHandleTime(LocalDateTime.now());
        taskMapper.updateById(parent);
        WfNodeInstance node = nodeMapper.selectOne(new LambdaQueryWrapper<WfNodeInstance>()
                .eq(WfNodeInstance::getNodeRunId, parent.getNodeRunId()).last("LIMIT 1"));
        if (node != null) {
            node.setApprovedCount(nvl(node.getApprovedCount()) + 1);
            nodeMapper.updateById(node);
        }
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        ProcessNode processNode = graph.require(parent.getNodeId());
        if (nodePassed(node, parent)) {
            if (node != null) {
                closeNode(node, WfConstants.NODE_PASSED);
            }
            if (parent.getApprovalMode() != null && parent.getApprovalMode() == WfConstants.MODE_OR) {
                cancelOpenTasksOfRun(parent.getNodeRunId(), "或签已通过");
            }
            enter(instance, graph, processNode.getNext(), version, req);
        } else if (parent.getApprovalMode() != null && parent.getApprovalMode() == WfConstants.MODE_SEQ) {
            activateNext(parent);
        }
    }

    private void writeHistory(WfInstance instance, WfTask task, ProcessNode node, String action,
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

    private String nextNo(String prefix) {
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String key = "wf:no:" + prefix + ":" + day;
        Long seq = redisTemplate.opsForValue().increment(key);
        if (seq != null && seq == 1L) {
            redisTemplate.expire(key, Duration.ofDays(2));
        }
        return prefix + day + String.format("%04d", seq == null ? 1 : seq);
    }

    private String defaultTitle(LoginUser login, WfDefinitionVersion version, Map<String, Object> form) {
        Object roleName = form.get("roleName");
        if (roleName != null) {
            return displayName(login) + "申请" + roleName;
        }
        return displayName(login) + "发起" + version.getProcessName();
    }

    private String buildSummary(Map<String, Object> form) {
        Object reason = form.get("reason");
        if (reason == null) {
            return null;
        }
        String text = String.valueOf(reason);
        return text.length() > 200 ? text.substring(0, 200) : text;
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

    private LoginUser requireLogin() {
        LoginUser login = SecurityUtils.getLoginUser();
        if (login == null || login.getUserId() == null) {
            throw new ServiceException(401, "未登录或登录已过期");
        }
        return login;
    }

    private String displayName(LoginUser login) {
        return StringUtils.hasText(login.getNickname()) ? login.getNickname() : login.getUsername();
    }

    private String userName(SysUser user) {
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }

    private String requestId(WfActionDTO dto) {
        if (dto != null && StringUtils.hasText(dto.getRequestId())) {
            return dto.getRequestId().trim();
        }
        return UUID.randomUUID().toString().replace("-", "");
    }

    private int nvl(Integer value) {
        return value == null ? 0 : value;
    }

    @Transactional(rollbackFor = Exception.class)
    public void returnTask(Long taskId, com.example.permission.modules.workflow.dto.WfCollabDTO dto) {
        if (dto == null || !StringUtils.hasText(dto.getReason())) {
            throw new ServiceException("退回必须填写原因");
        }
        LoginUser login = requireLogin();
        WfTask task = requirePendingTask(taskId, login);
        WfInstance instance = lockRunning(task.getInstanceId());
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        ProcessNode node = graph.require(task.getNodeId());
        if (Boolean.FALSE.equals(node.getAllowReturn())) {
            throw new ServiceException("当前节点不允许退回");
        }
        String target = StringUtils.hasText(dto.getTargetNodeId()) ? dto.getTargetNodeId().trim() : "start";
        assertReturnTarget(instance, graph, task, target);
        cancelOpenTasks(instance.getId(), "审批退回");
        WfNodeInstance nodeInstance = nodeMapper.selectOne(new LambdaQueryWrapper<WfNodeInstance>()
                .eq(WfNodeInstance::getNodeRunId, task.getNodeRunId()).last("LIMIT 1"));
        if (nodeInstance != null) {
            closeNode(nodeInstance, WfConstants.NODE_RETURNED);
        }
        writeHistory(instance, task, node, "RETURN", login, dto.getOpinion(), dto.getReason(), requestId(toAction(dto)), 1, null);
        if ("start".equals(target) || graph.getStart().getId().equals(target)) {
            instance.setStatus(WfConstants.INST_RETURNED);
            instance.setCurrentNodeId(graph.getStart().getId());
            instance.setCurrentNodeName(graph.getStart().getName());
            instance.setCurrentNodeRunId(null);
            instanceMapper.updateById(instance);
            messageService.send(instance.getId(), task.getId(), null, WfConstants.MSG_RETURNED,
                    "申请被退回", instance.getTitle(), login.getUserId(), displayName(login),
                    instance.getStarterId(), instance.getStarterName(), "return:" + instance.getId() + ":" + instance.getSubmitCount());
            return;
        }
        enter(instance, graph, target, version, requestId(toAction(dto)));
    }

    @Transactional(rollbackFor = Exception.class)
    public void transfer(Long taskId, com.example.permission.modules.workflow.dto.WfCollabDTO dto) {
        if (dto == null || dto.getTargetUserId() == null || !StringUtils.hasText(dto.getReason())) {
            throw new ServiceException("转办必须指定接收人并填写原因");
        }
        LoginUser login = requireLogin();
        WfTask task = requirePendingTask(taskId, login);
        WfInstance instance = lockRunning(task.getInstanceId());
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        ProcessNode node = graphParser.parse(version.getProcessConfig()).require(task.getNodeId());
        if (Boolean.FALSE.equals(node.getAllowTransfer())) {
            throw new ServiceException("当前节点不允许转办");
        }
        if (dto.getTargetUserId().equals(login.getUserId()) || dto.getTargetUserId().equals(instance.getStarterId())) {
            throw new ServiceException("不能转办给自己或发起人");
        }
        SysUser target = userMapper.selectById(dto.getTargetUserId());
        if (target == null || !Constants.STATUS_NORMAL.equals(target.getStatus())) {
            throw new ServiceException("转办对象不存在或已停用");
        }
        task.setStatus(WfConstants.TASK_TRANSFERRED);
        task.setCancelReason(dto.getReason());
        task.setHandleTime(LocalDateTime.now());
        task.setOperatorId(login.getUserId());
        task.setOperatorName(displayName(login));
        taskMapper.updateById(task);
        WfTask next = copySeat(task, target);
        taskMapper.insert(next);
        writeHistory(instance, task, node, "TRANSFER", login, null, dto.getReason(), requestId(toAction(dto)), 1, null);
        messageService.send(instance.getId(), next.getId(), null, WfConstants.MSG_TRANSFER,
                "转办给你审批", instance.getTitle(), login.getUserId(), displayName(login),
                target.getId(), userName(target), "transfer:" + next.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void addSign(Long taskId, com.example.permission.modules.workflow.dto.WfCollabDTO dto) {
        if (dto == null || dto.getUserIds() == null || dto.getUserIds().isEmpty() || !StringUtils.hasText(dto.getReason())) {
            throw new ServiceException("加签必须选择人员并填写原因");
        }
        LoginUser login = requireLogin();
        WfTask task = requirePendingTask(taskId, login);
        if (task.getTaskType() != null && task.getTaskType() == WfConstants.TASK_TYPE_SIGN) {
            throw new ServiceException("加签任务不能继续加签");
        }
        WfInstance instance = lockRunning(task.getInstanceId());
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        ProcessNode node = graphParser.parse(version.getProcessConfig()).require(task.getNodeId());
        if (Boolean.FALSE.equals(node.getAllowAddSign())) {
            throw new ServiceException("当前节点不允许加签");
        }
        String signType = "after".equalsIgnoreCase(dto.getSignType()) ? "after" : "before";
        com.example.permission.modules.workflow.entity.WfSignGroup group = new com.example.permission.modules.workflow.entity.WfSignGroup();
        group.setInstanceId(instance.getId());
        group.setNodeRunId(task.getNodeRunId());
        group.setParentTaskId(task.getId());
        group.setSignType(signType);
        group.setStatus(0);
        group.setCreateTime(LocalDateTime.now());
        group.setUpdateTime(LocalDateTime.now());
        signGroupMapper.insert(group);
        if ("before".equals(signType)) {
            task.setStatus(WfConstants.TASK_SUSPENDED);
            taskMapper.updateById(task);
        } else {
            task.setStatus(WfConstants.TASK_SUSPENDED);
            taskMapper.updateById(task);
        }
        int slot = 1000;
        for (Long userId : dto.getUserIds()) {
            if (userId == null || userId.equals(login.getUserId()) || userId.equals(instance.getStarterId())) {
                throw new ServiceException("加签对象不合法");
            }
            SysUser user = userMapper.selectById(userId);
            if (user == null || !Constants.STATUS_NORMAL.equals(user.getStatus())) {
                throw new ServiceException("加签对象不存在或已停用");
            }
            WfTask sign = copySeat(task, user);
            sign.setTaskType(WfConstants.TASK_TYPE_SIGN);
            sign.setParentTaskId(task.getId());
            sign.setSignGroupId(group.getId());
            sign.setSlotNo(slot++);
            sign.setApprovalMode(WfConstants.MODE_AND);
            taskMapper.insert(sign);
            messageService.send(instance.getId(), sign.getId(), null, WfConstants.MSG_TODO,
                    "待你加签审批", instance.getTitle(), login.getUserId(), displayName(login),
                    user.getId(), userName(user), "sign:" + sign.getId());
        }
        writeHistory(instance, task, node, "ADD_SIGN", login, null, dto.getReason(), requestId(toAction(dto)), 1, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void resubmit(Long instanceId, com.example.permission.modules.workflow.dto.WfResubmitDTO dto) {
        LoginUser login = requireLogin();
        WfInstance instance = instanceMapper.selectForUpdate(instanceId);
        if (instance == null) {
            throw new ServiceException("流程实例不存在");
        }
        if (!login.getUserId().equals(instance.getStarterId())) {
            throw new ServiceException(403, "只能重新提交自己的申请");
        }
        if (instance.getStatus() == null || instance.getStatus() != WfConstants.INST_RETURNED) {
            throw new ServiceException("当前状态不能重新提交");
        }
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        Map<String, Object> formData = dto.getFormData() == null ? wfJson.readMap(instance.getFormData()) : new HashMap<String, Object>(dto.getFormData());
        if (WfConstants.BIZ_ROLE_APPLY.equals(version.getBusinessType())) {
            formData = roleApplyService.validateAndEnrich(formData);
        } else if (StringUtils.hasText(version.getFormSnapshot())) {
            ProcessGraph startGraph = graphParser.parse(version.getProcessConfig());
            Map<String, String> access = fieldPolicyService.accessOf(startGraph, startGraph.getStart().getId(), true, false, false);
            formSchemaValidator.validateSubmit(version.getFormSnapshot(), formData, access, true);
        }
        int rev = (instance.getFormRevision() == null ? 0 : instance.getFormRevision()) + 1;
        instance.setFormData(wfJson.write(formData));
        instance.setFormRevision(rev);
        instance.setSubmitCount((instance.getSubmitCount() == null ? 1 : instance.getSubmitCount()) + 1);
        instance.setStatus(WfConstants.INST_RUNNING);
        instanceMapper.updateById(instance);
        saveRevision(instance, rev, null, login.getUserId(), formData, formData.keySet());
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        writeHistory(instance, null, graph.getStart(), "RESUBMIT", login, null, "重新提交",
                dto.getRequestId() == null ? UUID.randomUUID().toString().replace("-", "") : dto.getRequestId(), 1, formData);
        enter(instance, graph, graph.getStart().getNext(), version,
                dto.getRequestId() == null ? UUID.randomUUID().toString().replace("-", "") : dto.getRequestId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void urge(Long instanceId, WfActionDTO dto) {
        LoginUser login = requireLogin();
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
            taskMapper.updateById(task);
            messageService.send(instance.getId(), task.getId(), null, WfConstants.MSG_URGE,
                    "请尽快审批", instance.getTitle(), login.getUserId(), displayName(login),
                    task.getAssigneeId(), task.getAssigneeName(),
                    "urge:" + task.getId() + ":" + (dto != null && StringUtils.hasText(dto.getRequestId()) ? dto.getRequestId() : now.toString()));
        }
        writeHistory(instance, null, null, "URGE", login, null, dto == null ? null : dto.getReason(),
                requestId(dto), 1, null);
    }

    public void retryIncident(Long incidentId) {
        com.example.permission.modules.workflow.entity.WfIncident incident = incidentService.require(incidentId);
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
            instanceMapper.updateById(instance);
            enter(instance, graph, nodeId, version, "retry-" + incidentId);
            incidentService.close(incidentId, "已重新解析失败节点");
            return;
        }
        throw new ServiceException("当前异常不能自动重试");
    }

    public List<Map<String, Object>> returnTargets(Long instanceId, String currentNodeId) {
        WfInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null) {
            throw new ServiceException("流程实例不存在");
        }
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        List<Map<String, Object>> targets = new ArrayList<Map<String, Object>>();
        Map<String, Object> startTarget = new LinkedHashMap<String, Object>();
        startTarget.put("id", "start");
        startTarget.put("name", "发起人");
        targets.add(startTarget);
        List<WfNodeInstance> nodes = nodeMapper.selectList(new LambdaQueryWrapper<WfNodeInstance>()
                .eq(WfNodeInstance::getInstanceId, instanceId)
                .eq(WfNodeInstance::getNodeType, "approve")
                .orderByAsc(WfNodeInstance::getId));
        Set<String> seen = new HashSet<String>();
        for (WfNodeInstance node : nodes) {
            if (node.getNodeId() == null || node.getNodeId().equals(currentNodeId) || !seen.add(node.getNodeId())) {
                continue;
            }
            if (!graph.getNodes().containsKey(node.getNodeId()) || !isUpstream(graph, node.getNodeId(), currentNodeId)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("id", node.getNodeId());
            item.put("name", node.getNodeName());
            targets.add(item);
        }
        return targets;
    }

    private void assertReturnTarget(WfInstance instance, ProcessGraph graph, WfTask task, String target) {
        if ("start".equals(target) || graph.getStart().getId().equals(target)) {
            return;
        }
        if (!graph.getNodes().containsKey(target)) {
            throw new ServiceException("退回目标节点不存在");
        }
        ProcessNode targetNode = graph.require(target);
        if (!"approve".equals(targetNode.getType())) {
            throw new ServiceException("只能退回到发起人或已审批过的节点");
        }
        if (target.equals(task.getNodeId())) {
            throw new ServiceException("不能退回到当前节点");
        }
        if (!isUpstream(graph, target, task.getNodeId())) {
            throw new ServiceException("只能退回到当前节点之前的审批节点");
        }
        Long visited = nodeMapper.selectCount(new LambdaQueryWrapper<WfNodeInstance>()
                .eq(WfNodeInstance::getInstanceId, instance.getId())
                .eq(WfNodeInstance::getNodeId, target)
                .eq(WfNodeInstance::getNodeType, "approve"));
        if (visited == null || visited == 0) {
            throw new ServiceException("只能退回到已经走过的审批节点");
        }
    }

    private boolean isUpstream(ProcessGraph graph, String fromId, String currentId) {
        if (!StringUtils.hasText(fromId) || !StringUtils.hasText(currentId) || fromId.equals(currentId)) {
            return false;
        }
        return canReach(graph, fromId, currentId, new HashSet<String>());
    }

    private boolean canReach(ProcessGraph graph, String fromId, String targetId, Set<String> seen) {
        if (!seen.add(fromId) || !graph.getNodes().containsKey(fromId)) {
            return false;
        }
        ProcessNode node = graph.require(fromId);
        if ("condition".equals(node.getType()) && node.getBranches() != null) {
            for (com.example.permission.modules.workflow.engine.ProcessBranch branch : node.getBranches()) {
                if (targetId.equals(branch.getNext()) || canReach(graph, branch.getNext(), targetId, seen)) {
                    return true;
                }
            }
            return false;
        }
        if (!StringUtils.hasText(node.getNext())) {
            return false;
        }
        return targetId.equals(node.getNext()) || canReach(graph, node.getNext(), targetId, seen);
    }

    private WfTask requirePendingTask(Long taskId, LoginUser login) {
        WfTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("审批任务不存在");
        }
        if (task.getStatus() == null || task.getStatus() != WfConstants.TASK_PENDING) {
            throw new ServiceException("任务已处理或尚未轮到当前审批人");
        }
        if (!login.getUserId().equals(task.getAssigneeId())) {
            throw new ServiceException(403, "只能处理分配给自己的审批任务");
        }
        return task;
    }

    private WfTask copySeat(WfTask task, SysUser target) {
        WfTask next = new WfTask();
        next.setTaskNo(nextNo("TK"));
        next.setInstanceId(task.getInstanceId());
        next.setNodeId(task.getNodeId());
        next.setNodeName(task.getNodeName());
        next.setNodeRunId(task.getNodeRunId());
        next.setTaskType(task.getTaskType() == null ? 1 : task.getTaskType());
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

    private WfActionDTO toAction(com.example.permission.modules.workflow.dto.WfCollabDTO dto) {
        WfActionDTO action = new WfActionDTO();
        if (dto != null) {
            action.setOpinion(dto.getOpinion());
            action.setReason(dto.getReason());
            action.setRequestId(dto.getRequestId());
        }
        return action;
    }
}
