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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        Map<String, Object> formData = dto.getFormData() == null ? new HashMap<String, Object>() : new HashMap<String, Object>(dto.getFormData());
        if (WfConstants.BIZ_ROLE_APPLY.equals(version.getBusinessType())) {
            formData = roleApplyService.validateAndEnrich(formData);
        }
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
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
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        if (forbidSelfApprove(version) && login.getUserId().equals(instance.getStarterId())) {
            throw new ServiceException("不能审批自己发起的申请");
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
                .eq(WfTask::getStatus, WfConstants.TASK_PENDING));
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
        List<SysUser> users = resolveAssignees(node);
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
            task.setAssigneeType("role".equals(node.getAssigneeType()) ? WfConstants.ASSIGNEE_ROLE : WfConstants.ASSIGNEE_USER);
            task.setAssigneeId(user.getId());
            task.setAssigneeName(userName(user));
            task.setOriginalAssigneeId(user.getId());
            task.setOriginalAssigneeName(userName(user));
            if ("role".equals(node.getAssigneeType()) && node.getAssigneeIds() != null && node.getAssigneeIds().size() == 1) {
                task.setSourceRoleId(node.getAssigneeIds().get(0));
            }
            task.setSlotNo(slot);
            task.setAssignmentNo(1);
            task.setSequenceNo(slot);
            boolean active = mode != WfConstants.MODE_SEQ || slot == 1;
            task.setStatus(active ? WfConstants.TASK_PENDING : WfConstants.TASK_WAITING);
            task.setReceiveTime(active ? LocalDateTime.now() : null);
            task.setUrgeCount(0);
            task.setLockVersion(0);
            taskMapper.insert(task);
            if (active) {
                messageService.send(instance.getId(), task.getId(), null, WfConstants.MSG_TODO,
                        "待你审批", instance.getTitle(), instance.getStarterId(), instance.getStarterName(),
                        user.getId(), userName(user), "todo:" + task.getId());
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
        writeHistory(instance, null, null, "ERROR", null, null, message, "error-" + instance.getId(), 1, null);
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
}
