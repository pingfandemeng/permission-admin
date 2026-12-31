package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.role.entity.SysRole;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.dto.WfPageQuery;
import com.example.permission.modules.workflow.engine.ProcessGraph;
import com.example.permission.modules.workflow.engine.ProcessGraphParser;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.entity.WfCc;
import com.example.permission.modules.workflow.entity.WfDefinition;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.entity.WfTaskHistory;
import com.example.permission.modules.workflow.mapper.WfCcMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionVersionMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfTaskHistoryMapper;
import com.example.permission.modules.workflow.mapper.WfTaskMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.example.permission.modules.workflow.vo.WfCcVO;
import com.example.permission.modules.workflow.vo.WfDetailVO;
import com.example.permission.modules.workflow.vo.WfInstanceVO;
import com.example.permission.modules.workflow.vo.WfOptionVO;
import com.example.permission.modules.workflow.vo.WfStartFormVO;
import com.example.permission.modules.workflow.vo.WfStartableVO;
import com.example.permission.modules.workflow.vo.WfSummaryVO;
import com.example.permission.modules.workflow.vo.WfTaskHistoryVO;
import com.example.permission.modules.workflow.vo.WfTaskVO;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class WfQueryService {

    private final WfDefinitionMapper definitionMapper;
    private final WfDefinitionVersionMapper versionMapper;
    private final WfInstanceMapper instanceMapper;
    private final WfTaskMapper taskMapper;
    private final WfTaskHistoryMapper historyMapper;
    private final WfCcMapper ccMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final WfJson wfJson;
    private final WfMessageService messageService;
    private final FieldPolicyService fieldPolicyService;
    private final FormSchemaValidator formSchemaValidator;
    private final ProcessGraphParser graphParser;
    private final WfCollabService collabService;
    private final AssigneeResolver assigneeResolver;

    public List<WfStartableVO> startable() {
        LoginUser login = requireLogin();
        List<WfDefinition> list = definitionMapper.selectList(new LambdaQueryWrapper<WfDefinition>()
                .eq(WfDefinition::getStatus, Constants.STATUS_NORMAL)
                .isNotNull(WfDefinition::getCurrentVersionId)
                .orderByAsc(WfDefinition::getSort)
                .orderByAsc(WfDefinition::getId));
        List<WfStartableVO> result = new ArrayList<WfStartableVO>();
        for (WfDefinition definition : list) {
            WfDefinitionVersion version = versionMapper.selectById(definition.getCurrentVersionId());
            if (version != null && canStart(version, login)) {
                result.add(WfStartableVO.from(definition));
            }
        }
        return result;
    }

    public WfStartFormVO startFormView(Long definitionId) {
        LoginUser login = requireLogin();
        WfDefinition definition = definitionMapper.selectById(definitionId);
        if (definition == null || definition.getCurrentVersionId() == null
                || !Constants.STATUS_NORMAL.equals(definition.getStatus())) {
            throw new ServiceException("流程不可发起");
        }
        WfDefinitionVersion version = versionMapper.selectById(definition.getCurrentVersionId());
        if (version == null || !canStart(version, login)) {
            throw new ServiceException(403, "你不在该流程的发起范围内");
        }
        WfStartFormVO vo = new WfStartFormVO();
        vo.setId(definition.getId());
        vo.setProcessName(definition.getProcessName());
        vo.setProcessKey(definition.getProcessKey());
        vo.setBusinessType(definition.getBusinessType());
        vo.setFormType(definition.getFormType());
        vo.setDefinitionVersionId(version.getId());
        vo.setFormSchema(wfJson.readValue(version.getFormSnapshot()));
        vo.setDraftConfig(version.getFormSnapshot());
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        vo.setFieldAccess(fieldPolicyService.accessOf(graph, graph.getStart().getId(), true, false, false));
        if (vo.getFieldAccess() == null || vo.getFieldAccess().isEmpty()) {
            vo.setFieldAccess(formSchemaValidator.startAccess(version.getFormSnapshot()));
        }
        return vo;
    }

    public PageResult<WfTaskVO> todo(WfPageQuery query) {
        LoginUser login = requireLogin();
        Page<WfTask> page = taskMapper.selectPage(new Page<WfTask>(query.getPageNum(), query.getPageSize()),
                new LambdaQueryWrapper<WfTask>()
                        .eq(WfTask::getAssigneeId, login.getUserId())
                        .eq(WfTask::getStatus, WfConstants.TASK_PENDING)
                        .orderByDesc(WfTask::getReceiveTime));
        fillTask(page.getRecords());
        return PageResult.of(toTaskVOs(page.getRecords()), page.getTotal());
    }

    public PageResult<WfTaskVO> done(WfPageQuery query) {
        LoginUser login = requireLogin();
        Page<WfTask> page = taskMapper.selectPage(new Page<WfTask>(query.getPageNum(), query.getPageSize()),
                new LambdaQueryWrapper<WfTask>()
                        .eq(WfTask::getOperatorId, login.getUserId())
                        .eq(WfTask::getStatus, WfConstants.TASK_DONE)
                        .orderByDesc(WfTask::getHandleTime));
        fillTask(page.getRecords());
        return PageResult.of(toTaskVOs(page.getRecords()), page.getTotal());
    }

    public PageResult<WfInstanceVO> mine(WfPageQuery query) {
        LoginUser login = requireLogin();
        LambdaQueryWrapper<WfInstance> wrapper = new LambdaQueryWrapper<WfInstance>()
                .eq(WfInstance::getStarterId, login.getUserId());
        if (query.getStatus() != null) {
            wrapper.eq(WfInstance::getStatus, query.getStatus());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(WfInstance::getTitle, query.getKeyword().trim());
        }
        wrapper.orderByDesc(WfInstance::getId);
        Page<WfInstance> page = instanceMapper.selectPage(new Page<WfInstance>(query.getPageNum(), query.getPageSize()), wrapper);
        return PageResult.of(toInstanceVOs(page.getRecords()), page.getTotal());
    }

    public PageResult<WfInstanceVO> instances(WfPageQuery query) {
        LambdaQueryWrapper<WfInstance> wrapper = new LambdaQueryWrapper<WfInstance>();
        if (query.getStatus() != null) {
            wrapper.eq(WfInstance::getStatus, query.getStatus());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.and(w -> w.like(WfInstance::getTitle, query.getKeyword().trim())
                    .or().like(WfInstance::getInstanceNo, query.getKeyword().trim()));
        }
        if (StringUtils.hasText(query.getProcessKey())) {
            wrapper.eq(WfInstance::getProcessKey, query.getProcessKey().trim());
        }
        wrapper.orderByDesc(WfInstance::getId);
        Page<WfInstance> page = instanceMapper.selectPage(new Page<WfInstance>(query.getPageNum(), query.getPageSize()), wrapper);
        return PageResult.of(toInstanceVOs(page.getRecords()), page.getTotal());
    }

    public PageResult<WfCcVO> ccMine(WfPageQuery query) {
        LoginUser login = requireLogin();
        Page<WfCc> page = ccMapper.selectPage(new Page<WfCc>(query.getPageNum(), query.getPageSize()),
                new LambdaQueryWrapper<WfCc>()
                        .eq(WfCc::getCcUserId, login.getUserId())
                        .orderByDesc(WfCc::getId));
        for (WfCc cc : page.getRecords()) {
            WfInstance instance = instanceMapper.selectById(cc.getInstanceId());
            if (instance != null) {
                cc.setTitle(instance.getTitle());
                cc.setInstanceNo(instance.getInstanceNo());
                cc.setStarterName(instance.getStarterName());
                cc.setInstanceStatus(instance.getStatus());
            }
        }
        List<WfCcVO> rows = new ArrayList<WfCcVO>();
        for (WfCc cc : page.getRecords()) {
            rows.add(WfCcVO.from(cc));
        }
        return PageResult.of(rows, page.getTotal());
    }

    public void readCc(Long id) {
        LoginUser login = requireLogin();
        WfCc cc = ccMapper.selectById(id);
        if (cc == null || !login.getUserId().equals(cc.getCcUserId())) {
            throw new ServiceException("抄送记录不存在");
        }
        if (cc.getIsRead() == null || cc.getIsRead() == 0) {
            cc.setIsRead(1);
            cc.setReadTime(LocalDateTime.now());
            ccMapper.updateById(cc);
        }
    }

    public WfDetailVO detail(Long instanceId) {
        LoginUser login = requireLogin();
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
        List<WfTaskVO> taskVOs = toTaskVOs(taskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getInstanceId, instanceId)
                .orderByAsc(WfTask::getId)));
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

    public WfSummaryVO summary() {
        LoginUser login = requireLogin();
        WfSummaryVO vo = new WfSummaryVO();
        vo.setTodoCount(nvl(taskMapper.selectCount(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getAssigneeId, login.getUserId())
                .eq(WfTask::getStatus, WfConstants.TASK_PENDING))));
        vo.setStartedRunning(nvl(instanceMapper.selectCount(new LambdaQueryWrapper<WfInstance>()
                .eq(WfInstance::getStarterId, login.getUserId())
                .eq(WfInstance::getStatus, WfConstants.INST_RUNNING))));
        vo.setCcUnread(nvl(ccMapper.selectCount(new LambdaQueryWrapper<WfCc>()
                .eq(WfCc::getCcUserId, login.getUserId())
                .eq(WfCc::getIsRead, 0))));
        vo.setMessageUnread(messageService.unreadCount(login.getUserId()));
        return vo;
    }

    public List<WfOptionVO> roleOptions() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getStatus, Constants.STATUS_NORMAL)
                .ne(SysRole::getRoleKey, Constants.ROLE_ADMIN)
                .orderByAsc(SysRole::getSort));
        List<WfOptionVO> list = new ArrayList<WfOptionVO>();
        for (SysRole role : roles) {
            WfOptionVO vo = new WfOptionVO();
            vo.setId(role.getId());
            vo.setName(role.getRoleName());
            vo.setExtra(role.getRoleKey());
            list.add(vo);
        }
        return list;
    }

    public List<WfOptionVO> userOptions() {
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getStatus, Constants.STATUS_NORMAL)
                .orderByAsc(SysUser::getId)
                .last("LIMIT 200"));
        List<WfOptionVO> list = new ArrayList<WfOptionVO>();
        for (SysUser user : users) {
            WfOptionVO vo = new WfOptionVO();
            vo.setId(user.getId());
            vo.setName(StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername());
            vo.setExtra(user.getUsername());
            list.add(vo);
        }
        return list;
    }

    public List<WfOptionVO> roleAdminOptions() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getStatus, Constants.STATUS_NORMAL)
                .orderByAsc(SysRole::getSort));
        List<WfOptionVO> list = new ArrayList<WfOptionVO>();
        for (SysRole role : roles) {
            WfOptionVO vo = new WfOptionVO();
            vo.setId(role.getId());
            vo.setName(role.getRoleName());
            vo.setExtra(role.getRoleKey());
            list.add(vo);
        }
        return list;
    }

    /** 流程设计器：按节点配置预览审批人 */
    public List<WfOptionVO> previewAssignees(Map<String, Object> body) {
        if (body == null) {
            throw new ServiceException("请求参数不能为空");
        }
        ProcessNode node = new ProcessNode();
        Object assigneeType = body.get("assigneeType");
        node.setAssigneeType(assigneeType == null ? null : String.valueOf(assigneeType));
        node.setDeptId(parseLong(body.get("deptId"), "部门ID"));
        node.setPostId(parseLong(body.get("postId"), "岗位ID"));
        node.setLeaderLevel(parseInt(body.get("leaderLevel"), "审批层级"));
        Long starterId = parseLong(body.get("starterId"), "发起人ID");
        List<SysUser> users = assigneeResolver.preview(node, starterId == null ? 1L : starterId);
        List<WfOptionVO> list = new ArrayList<WfOptionVO>();
        for (SysUser user : users) {
            WfOptionVO vo = new WfOptionVO();
            vo.setId(user.getId());
            vo.setName(user.getNickname() == null ? user.getUsername() : user.getNickname());
            vo.setExtra(user.getUsername());
            list.add(vo);
        }
        return list;
    }

    private Long parseLong(Object value, String label) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new ServiceException(label + "格式不正确");
        }
    }

    private Integer parseInt(Object value, String label) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new ServiceException(label + "格式不正确");
        }
    }

    private boolean canStart(WfDefinitionVersion version, LoginUser login) {
        int scope = version.getStartScope() == null ? WfConstants.SCOPE_ALL : version.getStartScope();
        if (scope == WfConstants.SCOPE_ALL) {
            return true;
        }
        Map<String, Object> config = wfJson.readMap(version.getStartScopeConfig());
        if (scope == WfConstants.SCOPE_USER) {
            return containsId(config.get("userIds"), login.getUserId());
        }
        if (scope == WfConstants.SCOPE_ROLE) {
            List<Long> roleIds = roleMapper.selectRoleIdsByUserId(login.getUserId());
            if (roleIds == null) {
                return false;
            }
            for (Long roleId : roleIds) {
                if (containsId(config.get("roleIds"), roleId)) {
                    return true;
                }
            }
        }
        return false;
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

    private void fillTask(List<WfTask> tasks) {
        for (WfTask task : tasks) {
            WfInstance instance = instanceMapper.selectById(task.getInstanceId());
            if (instance != null) {
                task.setInstanceNo(instance.getInstanceNo());
                task.setTitle(instance.getTitle());
                task.setStarterName(instance.getStarterName());
                task.setProcessName(instance.getProcessName());
            }
        }
    }

    private List<WfTaskVO> toTaskVOs(List<WfTask> tasks) {
        List<WfTaskVO> list = new ArrayList<WfTaskVO>();
        if (tasks != null) {
            for (WfTask task : tasks) {
                list.add(WfTaskVO.from(task));
            }
        }
        return list;
    }

    private List<WfInstanceVO> toInstanceVOs(List<WfInstance> instances) {
        List<WfInstanceVO> list = new ArrayList<WfInstanceVO>();
        if (instances != null) {
            for (WfInstance instance : instances) {
                list.add(WfInstanceVO.from(instance));
            }
        }
        return list;
    }

    private LoginUser requireLogin() {
        LoginUser login = SecurityUtils.getLoginUser();
        if (login == null || login.getUserId() == null) {
            throw new ServiceException(401, "未登录或登录已过期");
        }
        return login;
    }

    private long nvl(Long value) {
        return value == null ? 0 : value;
    }
}
