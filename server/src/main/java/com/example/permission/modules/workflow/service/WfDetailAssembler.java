package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.engine.ProcessGraph;
import com.example.permission.modules.workflow.engine.ProcessGraphParser;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.entity.WfCc;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.entity.WfTaskHistory;
import com.example.permission.modules.workflow.mapper.WfCcMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionVersionMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfTaskHistoryMapper;
import com.example.permission.modules.workflow.mapper.WfTaskMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.example.permission.modules.workflow.vo.WfCcVO;
import com.example.permission.modules.workflow.vo.WfDetailVO;
import com.example.permission.modules.workflow.vo.WfInstanceVO;
import com.example.permission.modules.workflow.vo.WfTaskHistoryVO;
import com.example.permission.modules.workflow.vo.WfTaskVO;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 流程实例详情组装：权限裁剪、表单字段权限投影、任务/历史/抄送与可执行动作
 */
@Service
@RequiredArgsConstructor
public class WfDetailAssembler {

    private final WfDefinitionVersionMapper versionMapper;
    private final WfInstanceMapper instanceMapper;
    private final WfTaskMapper taskMapper;
    private final WfTaskHistoryMapper historyMapper;
    private final WfCcMapper ccMapper;
    private final WfJson wfJson;
    private final FieldPolicyService fieldPolicyService;
    private final ProcessGraphParser graphParser;
    private final WfCollabService collabService;

    public WfDetailVO detail(Long instanceId) {
        LoginUser login = SecurityUtils.requireLogin();
        WfInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null) {
            throw new ServiceException("流程实例不存在");
        }
        if (!canView(instance, login)) {
            throw new ServiceException(403, "无权查看该流程");
        }
        WfDefinitionVersion version = versionMapper.selectById(instance.getDefinitionVersionId());
        boolean admin = login.getPermissions() != null && (login.getPermissions().contains(Constants.ALL_PERMISSION)
                || login.getPermissions().contains("workflow:instance:query"));
        WfTask myTask = taskMapper.selectOne(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .eq(WfTask::getAssigneeId, login.getUserId())
                .eq(WfTask::getStatus, WfConstants.TASK_PENDING)
                .last("LIMIT 1"));
        boolean starter = login.getUserId().equals(instance.getStarterId());
        Long ccCount = ccMapper.selectCount(new LambdaQueryWrapper<WfCc>()
                .eq(WfCc::getInstanceId, instanceId)
                .eq(WfCc::getCcUserId, login.getUserId()));
        boolean ccOnly = !admin && !starter && myTask == null && ccCount != null && ccCount > 0
                && taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .and(w -> w.eq(WfTask::getAssigneeId, login.getUserId()).or().eq(WfTask::getOperatorId, login.getUserId()))) == 0;
        Map<String, String> access = new LinkedHashMap<String, String>();
        if (version != null) {
            ProcessGraph graph = graphParser.parse(version.getProcessConfig());
            String nodeId = myTask != null ? myTask.getNodeId() : (starter ? graph.getStart().getId() : instance.getCurrentNodeId());
            access = fieldPolicyService.accessOf(graph, nodeId, starter, ccOnly, admin);
        }
        Map<String, Object> rawForm = wfJson.readMap(instance.getFormData());
        Map<String, Object> projected = fieldPolicyService.project(rawForm,
                version == null ? null : version.getFormSnapshot(), access, admin);
        WfDetailVO vo = new WfDetailVO();
        vo.setInstance(WfInstanceVO.from(instance));
        vo.setFormData(projected);
        vo.setFormSchema(version == null ? null : wfJson.readValue(version.getFormSnapshot()));
        vo.setProcessConfig(admin ? (version == null ? null : wfJson.readValue(version.getProcessConfig())) : null);
        vo.setFieldAccess(access);
        vo.setFormRevision(instance.getFormRevision());
        vo.setDefinitionVersionId(instance.getDefinitionVersionId());
        List<WfTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .orderByAsc(WfTask::getId));
        List<WfTaskVO> taskVOs = new ArrayList<WfTaskVO>();
        for (WfTask task : tasks) {
            taskVOs.add(WfTaskVO.from(task));
        }
        vo.setTasks(taskVOs);
        List<WfTaskHistory> histories = historyMapper.selectList(new LambdaQueryWrapper<WfTaskHistory>()
                .eq(WfTaskHistory::getInstanceId, instanceId)
                .orderByAsc(WfTaskHistory::getId));
        List<WfTaskHistoryVO> historyVOs = new ArrayList<WfTaskHistoryVO>();
        for (WfTaskHistory history : histories) {
            if (!admin) {
                history.setFormSnapshot(null);
            }
            historyVOs.add(WfTaskHistoryVO.from(history));
        }
        vo.setHistories(historyVOs);
        List<WfCc> ccList = ccMapper.selectList(new LambdaQueryWrapper<WfCc>()
                .eq(WfCc::getInstanceId, instanceId)
                .orderByAsc(WfCc::getId));
        List<WfCcVO> ccVOs = new ArrayList<WfCcVO>();
        for (WfCc cc : ccList) {
            ccVOs.add(WfCcVO.from(cc));
        }
        vo.setCcList(ccVOs);
        vo.setMyTaskId(myTask == null ? null : myTask.getId());
        vo.setCanApprove(myTask != null && instance.getStatus() != null && instance.getStatus() == WfConstants.INST_RUNNING);
        Long handled = taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .eq(WfTask::getStatus, WfConstants.TASK_DONE));
        vo.setCanWithdraw(login.getUserId().equals(instance.getStarterId())
                && instance.getStatus() != null && instance.getStatus() == WfConstants.INST_RUNNING
                && (handled == null || handled == 0));
        boolean nodeAllowsReturn = true;
        boolean nodeAllowsTransfer = true;
        boolean nodeAllowsAddSign = true;
        if (myTask != null && version != null) {
            ProcessNode current = graphParser.parse(version.getProcessConfig()).require(myTask.getNodeId());
            nodeAllowsReturn = !Boolean.FALSE.equals(current.getAllowReturn());
            nodeAllowsTransfer = !Boolean.FALSE.equals(current.getAllowTransfer());
            nodeAllowsAddSign = !Boolean.FALSE.equals(current.getAllowAddSign());
        }
        vo.setCanReturn(vo.isCanApprove() && nodeAllowsReturn);
        vo.setCanTransfer(vo.isCanApprove() && nodeAllowsTransfer);
        vo.setCanAddSign(vo.isCanApprove() && nodeAllowsAddSign);
        vo.setCanUrge(starter && instance.getStatus() != null && instance.getStatus() == WfConstants.INST_RUNNING);
        vo.setCanResubmit(starter && instance.getStatus() != null && instance.getStatus() == WfConstants.INST_RETURNED);
        vo.setReturnTargets(vo.isCanReturn() ? collabService.returnTargets(instanceId, myTask.getNodeId())
                : new ArrayList<Map<String, Object>>());
        return vo;
    }

    private boolean canView(WfInstance instance, LoginUser login) {
        if (login.getPermissions() != null && (login.getPermissions().contains(Constants.ALL_PERMISSION)
                || login.getPermissions().contains("workflow:instance:query"))) {
            return true;
        }
        if (login.getUserId().equals(instance.getStarterId())) {
            return true;
        }
        Long task = taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instance.getId())
                .and(w -> w.eq(WfTask::getAssigneeId, login.getUserId()).or().eq(WfTask::getOperatorId, login.getUserId())));
        if (task != null && task > 0) {
            return true;
        }
        Long cc = ccMapper.selectCount(new LambdaQueryWrapper<WfCc>()
                .eq(WfCc::getInstanceId, instance.getId())
                .eq(WfCc::getCcUserId, login.getUserId()));
        return cc != null && cc > 0;
    }
}
