package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.dto.WfPageQuery;
import com.example.permission.modules.workflow.engine.ProcessGraph;
import com.example.permission.modules.workflow.engine.ProcessGraphParser;
import com.example.permission.modules.workflow.entity.WfCc;
import com.example.permission.modules.workflow.entity.WfDefinition;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.mapper.WfCcMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionVersionMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfTaskMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.example.permission.modules.workflow.vo.WfCcVO;
import com.example.permission.modules.workflow.vo.WfInstanceVO;
import com.example.permission.modules.workflow.vo.WfStartFormVO;
import com.example.permission.modules.workflow.vo.WfStartableVO;
import com.example.permission.modules.workflow.vo.WfSummaryVO;
import com.example.permission.modules.workflow.vo.WfTaskVO;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工作台与流程实例列表查询：可发起流程、待办/已办、我发起的、抄送、汇总、实例分页
 */
@Service
@RequiredArgsConstructor
public class WfWorkbenchQueryService {

    private final WfDefinitionMapper definitionMapper;
    private final WfDefinitionVersionMapper versionMapper;
    private final WfInstanceMapper instanceMapper;
    private final WfTaskMapper taskMapper;
    private final WfCcMapper ccMapper;
    private final WfJson wfJson;
    private final WfMessageService messageService;
    private final FieldPolicyService fieldPolicyService;
    private final FormSchemaValidator formSchemaValidator;
    private final ProcessGraphParser graphParser;
    private final WfStartScopeService startScopeService;

    public List<WfStartableVO> startable() {
        LoginUser login = SecurityUtils.requireLogin();
        List<WfDefinition> list = definitionMapper.selectList(new LambdaQueryWrapper<WfDefinition>()
                .eq(WfDefinition::getStatus, Constants.STATUS_NORMAL)
                .isNotNull(WfDefinition::getCurrentVersionId)
                .orderByAsc(WfDefinition::getSort)
                .orderByAsc(WfDefinition::getId));
        List<WfStartableVO> result = new ArrayList<WfStartableVO>();
        for (WfDefinition definition : list) {
            WfDefinitionVersion version = versionMapper.selectById(definition.getCurrentVersionId());
            if (version != null && startScopeService.canStart(version, login.getUserId())) {
                result.add(WfStartableVO.from(definition));
            }
        }
        return result;
    }

    public WfStartFormVO startFormView(Long definitionId) {
        LoginUser login = SecurityUtils.requireLogin();
        WfDefinition definition = definitionMapper.selectById(definitionId);
        if (definition == null || definition.getCurrentVersionId() == null
                || !Constants.STATUS_NORMAL.equals(definition.getStatus())) {
            throw new ServiceException("流程不可发起");
        }
        WfDefinitionVersion version = versionMapper.selectById(definition.getCurrentVersionId());
        if (version == null || !startScopeService.canStart(version, login.getUserId())) {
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
        LoginUser login = SecurityUtils.requireLogin();
        Page<WfTask> page = taskMapper.selectPage(new Page<WfTask>(query.getPageNum(), query.getPageSize()),
                new LambdaQueryWrapper<WfTask>()
                        .eq(WfTask::getAssigneeId, login.getUserId())
                        .eq(WfTask::getStatus, WfConstants.TASK_PENDING)
                        .orderByDesc(WfTask::getReceiveTime));
        fillTask(page.getRecords());
        return PageResult.of(toTaskVOs(page.getRecords()), page.getTotal());
    }

    public PageResult<WfTaskVO> done(WfPageQuery query) {
        LoginUser login = SecurityUtils.requireLogin();
        Page<WfTask> page = taskMapper.selectPage(new Page<WfTask>(query.getPageNum(), query.getPageSize()),
                new LambdaQueryWrapper<WfTask>()
                        .eq(WfTask::getOperatorId, login.getUserId())
                        .eq(WfTask::getStatus, WfConstants.TASK_DONE)
                        .orderByDesc(WfTask::getHandleTime));
        fillTask(page.getRecords());
        return PageResult.of(toTaskVOs(page.getRecords()), page.getTotal());
    }

    public PageResult<WfInstanceVO> mine(WfPageQuery query) {
        LoginUser login = SecurityUtils.requireLogin();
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
        LoginUser login = SecurityUtils.requireLogin();
        Page<WfCc> page = ccMapper.selectPage(new Page<WfCc>(query.getPageNum(), query.getPageSize()),
                new LambdaQueryWrapper<WfCc>()
                        .eq(WfCc::getCcUserId, login.getUserId())
                        .orderByDesc(WfCc::getId));
        List<WfCc> records = page.getRecords();
        List<Long> instanceIds = new ArrayList<Long>();
        for (WfCc cc : records) {
            instanceIds.add(cc.getInstanceId());
        }
        Map<Long, WfInstance> instanceMap = loadInstanceMap(instanceIds);
        for (WfCc cc : records) {
            WfInstance instance = instanceMap.get(cc.getInstanceId());
            if (instance != null) {
                cc.setTitle(instance.getTitle());
                cc.setInstanceNo(instance.getInstanceNo());
                cc.setStarterName(instance.getStarterName());
                cc.setInstanceStatus(instance.getStatus());
            }
        }
        List<WfCcVO> rows = new ArrayList<WfCcVO>();
        for (WfCc cc : records) {
            rows.add(WfCcVO.from(cc));
        }
        return PageResult.of(rows, page.getTotal());
    }

    public void readCc(Long id) {
        LoginUser login = SecurityUtils.requireLogin();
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

    public WfSummaryVO summary() {
        LoginUser login = SecurityUtils.requireLogin();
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

    private void fillTask(List<WfTask> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            return;
        }
        List<Long> instanceIds = new ArrayList<Long>();
        for (WfTask task : tasks) {
            instanceIds.add(task.getInstanceId());
        }
        Map<Long, WfInstance> instanceMap = loadInstanceMap(instanceIds);
        for (WfTask task : tasks) {
            WfInstance instance = instanceMap.get(task.getInstanceId());
            if (instance != null) {
                task.setInstanceNo(instance.getInstanceNo());
                task.setTitle(instance.getTitle());
                task.setStarterName(instance.getStarterName());
                task.setProcessName(instance.getProcessName());
            }
        }
    }

    /** 按实例ID批量加载流程实例，避免列表逐行查询造成的 N+1 */
    private Map<Long, WfInstance> loadInstanceMap(Collection<Long> rawIds) {
        Map<Long, WfInstance> map = new HashMap<Long, WfInstance>();
        if (rawIds == null || rawIds.isEmpty()) {
            return map;
        }
        Set<Long> ids = new LinkedHashSet<Long>();
        for (Long id : rawIds) {
            if (id != null) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            return map;
        }
        List<WfInstance> instances = instanceMapper.selectBatchIds(ids);
        if (instances != null) {
            for (WfInstance instance : instances) {
                map.put(instance.getId(), instance);
            }
        }
        return map;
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

    private long nvl(Long value) {
        return value == null ? 0 : value;
    }
}
