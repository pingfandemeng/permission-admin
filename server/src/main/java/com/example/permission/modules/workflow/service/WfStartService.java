package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.UpdateUtils;
import com.example.permission.modules.system.org.service.OrgService;
import com.example.permission.modules.system.org.vo.UserOrgVO;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.dto.WfResubmitDTO;
import com.example.permission.modules.workflow.dto.WfStartDTO;
import com.example.permission.modules.workflow.engine.ProcessGraph;
import com.example.permission.modules.workflow.engine.ProcessGraphParser;
import com.example.permission.modules.workflow.entity.WfDefinition;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.mapper.WfDefinitionMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionVersionMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.example.permission.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 流程发起：发起申请、退回后重新提交、发起范围校验
 */
@Service
@RequiredArgsConstructor
public class WfStartService {

    private final WfEngineSupport support;
    private final WfFlowEngine flowEngine;
    private final WfDefinitionMapper definitionMapper;
    private final WfDefinitionVersionMapper versionMapper;
    private final WfInstanceMapper instanceMapper;
    private final RoleMapper roleMapper;
    private final ProcessGraphParser graphParser;
    private final WfJson wfJson;
    private final RoleApplyService roleApplyService;
    private final FieldPolicyService fieldPolicyService;
    private final FormSchemaValidator formSchemaValidator;
    private final OrgService orgService;

    @Transactional(rollbackFor = Exception.class)
    public Long start(WfStartDTO dto) {
        LoginUser login = support.requireLogin();
        String requestId = StringUtils.hasText(dto.getRequestId())
                ? dto.getRequestId().trim() : UUID.randomUUID().toString().replace("-", "");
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
        Map<String, Object> formData = dto.getFormData() == null
                ? new HashMap<String, Object>() : new HashMap<String, Object>(dto.getFormData());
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
        instance.setInstanceNo(support.nextNo("WF"));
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
        instance.setStarterName(support.displayName(login));
        UserOrgVO org = orgService.userOrg(login.getUserId());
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
        support.writeHistory(instance, null, graph.getStart(), "START", login, null, "发起申请", requestId, 1, formData);
        support.saveRevision(instance, 1, null, login.getUserId(), formData, null);
        flowEngine.enter(instance, graph, graph.getStart().getNext(), version, requestId);
        return instance.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void resubmit(Long instanceId, WfResubmitDTO dto) {
        LoginUser login = support.requireLogin();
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
        Map<String, Object> formData = dto.getFormData() == null
                ? wfJson.readMap(instance.getFormData()) : new HashMap<String, Object>(dto.getFormData());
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
        UpdateUtils.requireUpdated(instanceMapper.updateById(instance));
        support.saveRevision(instance, rev, null, login.getUserId(), formData, formData.keySet());
        ProcessGraph graph = graphParser.parse(version.getProcessConfig());
        String requestId = StringUtils.hasText(dto.getRequestId())
                ? dto.getRequestId().trim() : UUID.randomUUID().toString().replace("-", "");
        support.writeHistory(instance, null, graph.getStart(), "RESUBMIT", login, null, "重新提交",
                requestId, 1, formData);
        flowEngine.enter(instance, graph, graph.getStart().getNext(), version, requestId);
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

    private String defaultTitle(LoginUser login, WfDefinitionVersion version, Map<String, Object> form) {
        Object roleName = form.get("roleName");
        if (roleName != null) {
            return support.displayName(login) + "申请" + roleName;
        }
        return support.displayName(login) + "发起" + version.getProcessName();
    }

    private String buildSummary(Map<String, Object> form) {
        Object reason = form.get("reason");
        if (reason == null) {
            return null;
        }
        String text = String.valueOf(reason);
        return text.length() > 200 ? text.substring(0, 200) : text;
    }
}
