package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.UpdateUtils;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.dto.WfCollabDTO;
import com.example.permission.modules.workflow.engine.ProcessBranch;
import com.example.permission.modules.workflow.engine.ProcessGraph;
import com.example.permission.modules.workflow.engine.ProcessGraphParser;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfNodeInstance;
import com.example.permission.modules.workflow.entity.WfSignGroup;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.mapper.WfDefinitionVersionMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfNodeInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfSignGroupMapper;
import com.example.permission.modules.workflow.mapper.WfTaskMapper;
import com.example.permission.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 审批协作动作：退回、转办、加签及可退回节点查询
 */
@Service
@RequiredArgsConstructor
public class WfCollabService {

    private final WfEngineSupport support;
    private final WfFlowEngine flowEngine;
    private final WfDefinitionVersionMapper versionMapper;
    private final WfInstanceMapper instanceMapper;
    private final WfTaskMapper taskMapper;
    private final WfNodeInstanceMapper nodeMapper;
    private final WfSignGroupMapper signGroupMapper;
    private final UserMapper userMapper;
    private final ProcessGraphParser graphParser;
    private final WfMessageService messageService;

    @Transactional(rollbackFor = Exception.class)
    public void returnTask(Long taskId, WfCollabDTO dto) {
        if (dto == null || !StringUtils.hasText(dto.getReason())) {
            throw new ServiceException("退回必须填写原因");
        }
        LoginUser login = support.requireLogin();
        WfTask task = requirePendingTask(taskId, login);
        WfInstance instance = support.lockRunning(task.getInstanceId());
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        ProcessNode node = graph.require(task.getNodeId());
        if (Boolean.FALSE.equals(node.getAllowReturn())) {
            throw new ServiceException("当前节点不允许退回");
        }
        String target = StringUtils.hasText(dto.getTargetNodeId()) ? dto.getTargetNodeId().trim() : "start";
        assertReturnTarget(instance, graph, task, target);
        support.cancelOpenTasks(instance.getId(), "审批退回");
        WfNodeInstance nodeInstance = nodeMapper.selectOne(new LambdaQueryWrapper<WfNodeInstance>()
                .eq(WfNodeInstance::getNodeRunId, task.getNodeRunId()).last("LIMIT 1"));
        if (nodeInstance != null) {
            support.closeNode(nodeInstance, WfConstants.NODE_RETURNED);
        }
        String req = support.requestId(support.toAction(dto));
        support.writeHistory(instance, task, node, "RETURN", login, dto.getOpinion(), dto.getReason(), req, 1, null);
        if ("start".equals(target) || graph.getStart().getId().equals(target)) {
            instance.setStatus(WfConstants.INST_RETURNED);
            instance.setCurrentNodeId(graph.getStart().getId());
            instance.setCurrentNodeName(graph.getStart().getName());
            instance.setCurrentNodeRunId(null);
            UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
            messageService.send(instance.getId(), task.getId(), null, WfConstants.MSG_RETURNED,
                    "申请被退回", instance.getTitle(), login.getUserId(), support.displayName(login),
                    instance.getStarterId(), instance.getStarterName(),
                    "return:" + instance.getId() + ":" + instance.getSubmitCount());
            return;
        }
        flowEngine.enter(instance, graph, target, version, req);
    }

    @Transactional(rollbackFor = Exception.class)
    public void transfer(Long taskId, WfCollabDTO dto) {
        if (dto == null || dto.getTargetUserId() == null || !StringUtils.hasText(dto.getReason())) {
            throw new ServiceException("转办必须指定接收人并填写原因");
        }
        LoginUser login = support.requireLogin();
        WfTask task = requirePendingTask(taskId, login);
        WfInstance instance = support.lockRunning(task.getInstanceId());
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
        task.setOperatorName(support.displayName(login));
        UpdateUtils.requireUpdated(taskMapper.updateById(task));
        WfTask next = support.copySeat(task, target);
        taskMapper.insert(next);
        support.writeHistory(instance, task, node, "TRANSFER", login, null, dto.getReason(),
                support.requestId(support.toAction(dto)), 1, null);
        messageService.send(instance.getId(), next.getId(), null, WfConstants.MSG_TRANSFER,
                "转办给你审批", instance.getTitle(), login.getUserId(), support.displayName(login),
                target.getId(), support.userName(target), "transfer:" + next.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void addSign(Long taskId, WfCollabDTO dto) {
        if (dto == null || dto.getUserIds() == null || dto.getUserIds().isEmpty() || !StringUtils.hasText(dto.getReason())) {
            throw new ServiceException("加签必须选择人员并填写原因");
        }
        LoginUser login = support.requireLogin();
        WfTask task = requirePendingTask(taskId, login);
        if (task.getTaskType() != null && task.getTaskType() == WfConstants.TASK_TYPE_SIGN) {
            throw new ServiceException("加签任务不能继续加签");
        }
        WfInstance instance = support.lockRunning(task.getInstanceId());
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        ProcessNode node = graphParser.parse(version.getProcessConfig()).require(task.getNodeId());
        if (Boolean.FALSE.equals(node.getAllowAddSign())) {
            throw new ServiceException("当前节点不允许加签");
        }
        String signType = "after".equalsIgnoreCase(dto.getSignType()) ? "after" : "before";
        WfSignGroup group = new WfSignGroup();
        group.setInstanceId(instance.getId());
        group.setNodeRunId(task.getNodeRunId());
        group.setParentTaskId(task.getId());
        group.setSignType(signType);
        group.setStatus(0);
        group.setCreateTime(LocalDateTime.now());
        group.setUpdateTime(LocalDateTime.now());
        signGroupMapper.insert(group);
        task.setStatus(WfConstants.TASK_SUSPENDED);
        UpdateUtils.requireUpdated(taskMapper.updateById(task));
        int slot = 1000;
        for (Long userId : dto.getUserIds()) {
            if (userId == null || userId.equals(login.getUserId()) || userId.equals(instance.getStarterId())) {
                throw new ServiceException("加签对象不合法");
            }
            SysUser user = userMapper.selectById(userId);
            if (user == null || !Constants.STATUS_NORMAL.equals(user.getStatus())) {
                throw new ServiceException("加签对象不存在或已停用");
            }
            WfTask sign = support.copySeat(task, user);
            sign.setTaskType(WfConstants.TASK_TYPE_SIGN);
            sign.setParentTaskId(task.getId());
            sign.setSignGroupId(group.getId());
            sign.setSlotNo(slot++);
            sign.setApprovalMode(WfConstants.MODE_AND);
            taskMapper.insert(sign);
            messageService.send(instance.getId(), sign.getId(), null, WfConstants.MSG_TODO,
                    "待你加签审批", instance.getTitle(), login.getUserId(), support.displayName(login),
                    user.getId(), support.userName(user), "sign:" + sign.getId());
        }
        support.writeHistory(instance, task, node, "ADD_SIGN", login, null, dto.getReason(),
                support.requestId(support.toAction(dto)), 1, null);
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
            for (ProcessBranch branch : node.getBranches()) {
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
}
