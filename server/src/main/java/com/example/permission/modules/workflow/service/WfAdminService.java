package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.dto.WfCategoryDTO;
import com.example.permission.modules.workflow.dto.WfDefinitionDTO;
import com.example.permission.modules.workflow.dto.WfFormDTO;
import com.example.permission.modules.workflow.dto.WfPageQuery;
import com.example.permission.modules.workflow.engine.ProcessGraphParser;
import com.example.permission.modules.workflow.entity.WfCategory;
import com.example.permission.modules.workflow.entity.WfDefinition;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfForm;
import com.example.permission.modules.workflow.mapper.WfCategoryMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionMapper;
import com.example.permission.modules.workflow.mapper.WfDefinitionVersionMapper;
import com.example.permission.modules.workflow.mapper.WfFormMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.example.permission.modules.workflow.vo.WfCategoryVO;
import com.example.permission.modules.workflow.vo.WfDefinitionVO;
import com.example.permission.modules.workflow.vo.WfDefinitionVersionVO;
import com.example.permission.modules.workflow.vo.WfFormVO;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class WfAdminService {

    private final WfCategoryMapper categoryMapper;
    private final WfFormMapper formMapper;
    private final WfDefinitionMapper definitionMapper;
    private final WfDefinitionVersionMapper versionMapper;
    private final ProcessGraphParser graphParser;
    private final WfJson wfJson;
    private final FormSchemaValidator formSchemaValidator;

    public List<WfCategoryVO> categories() {
        List<WfCategory> categories = categoryMapper.selectList(new LambdaQueryWrapper<WfCategory>()
                .orderByAsc(WfCategory::getSort)
                .orderByAsc(WfCategory::getId));
        List<WfCategoryVO> list = new ArrayList<WfCategoryVO>();
        for (WfCategory category : categories) {
            list.add(WfCategoryVO.from(category));
        }
        return list;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long addCategory(WfCategoryDTO dto) {
        checkCategoryCode(dto.getCategoryCode(), null);
        WfCategory category = new WfCategory();
        fillCategory(category, dto);
        categoryMapper.insert(category);
        return category.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateCategory(Long id, WfCategoryDTO dto) {
        WfCategory category = requireCategory(id);
        checkCategoryCode(dto.getCategoryCode(), id);
        fillCategory(category, dto);
        categoryMapper.updateById(category);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteCategory(Long id) {
        requireCategory(id);
        Long used = definitionMapper.selectCount(new LambdaQueryWrapper<WfDefinition>().eq(WfDefinition::getCategoryId, id));
        if (used != null && used > 0) {
            throw new ServiceException("分类下仍有流程，不能删除");
        }
        categoryMapper.deleteById(id);
    }

    public PageResult<WfFormVO> formPage(WfPageQuery query) {
        LambdaQueryWrapper<WfForm> wrapper = new LambdaQueryWrapper<WfForm>();
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.and(w -> w.like(WfForm::getFormName, query.getKeyword().trim())
                    .or().like(WfForm::getFormKey, query.getKeyword().trim()));
        }
        if (query.getStatus() != null) {
            wrapper.eq(WfForm::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(WfForm::getSort).orderByDesc(WfForm::getId);
        Page<WfForm> page = formMapper.selectPage(new Page<WfForm>(query.getPageNum(), query.getPageSize()), wrapper);
        List<WfFormVO> rows = new ArrayList<WfFormVO>();
        for (WfForm form : page.getRecords()) {
            rows.add(WfFormVO.from(form));
        }
        return PageResult.of(rows, page.getTotal());
    }

    public WfFormVO formDetail(Long id) {
        return WfFormVO.from(requireForm(id));
    }

    private WfForm requireForm(Long id) {
        WfForm form = formMapper.selectById(id);
        if (form == null) {
            throw new ServiceException("表单不存在");
        }
        return form;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long addForm(WfFormDTO dto) {
        checkFormKey(dto.getFormKey(), null);
        WfForm form = new WfForm();
        fillForm(form, dto, true);
        formMapper.insert(form);
        return form.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateForm(Long id, WfFormDTO dto) {
        WfForm form = requireForm(id);
        checkFormKey(dto.getFormKey(), id);
        fillForm(form, dto, false);
        form.setFormVersion((form.getFormVersion() == null ? 1 : form.getFormVersion()) + 1);
        requireUpdated(formMapper.updateById(form));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteForm(Long id) {
        requireForm(id);
        Long used = definitionMapper.selectCount(new LambdaQueryWrapper<WfDefinition>().eq(WfDefinition::getFormId, id));
        if (used != null && used > 0) {
            throw new ServiceException("表单已被流程引用，不能删除");
        }
        formMapper.deleteById(id);
    }

    public PageResult<WfDefinitionVO> definitionPage(WfPageQuery query) {
        LambdaQueryWrapper<WfDefinition> wrapper = new LambdaQueryWrapper<WfDefinition>();
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.and(w -> w.like(WfDefinition::getProcessName, query.getKeyword().trim())
                    .or().like(WfDefinition::getProcessKey, query.getKeyword().trim()));
        }
        if (query.getCategoryId() != null) {
            wrapper.eq(WfDefinition::getCategoryId, query.getCategoryId());
        }
        if (query.getStatus() != null) {
            wrapper.eq(WfDefinition::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(WfDefinition::getSort).orderByDesc(WfDefinition::getId);
        Page<WfDefinition> page = definitionMapper.selectPage(new Page<WfDefinition>(query.getPageNum(), query.getPageSize()), wrapper);
        List<WfDefinitionVO> rows = new ArrayList<WfDefinitionVO>();
        for (WfDefinition definition : page.getRecords()) {
            rows.add(WfDefinitionVO.from(definition));
        }
        return PageResult.of(rows, page.getTotal());
    }

    public WfDefinitionVO definitionDetail(Long id) {
        return WfDefinitionVO.from(requireDefinition(id));
    }

    private WfDefinition requireDefinition(Long id) {
        WfDefinition definition = definitionMapper.selectById(id);
        if (definition == null) {
            throw new ServiceException("流程定义不存在");
        }
        return definition;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long addDefinition(WfDefinitionDTO dto) {
        checkProcessKey(dto.getProcessKey(), null);
        requireCategory(dto.getCategoryId());
        WfDefinition definition = new WfDefinition();
        fillDefinition(definition, dto);
        definition.setCurrentVersion(0);
        definition.setPublishStatus(WfConstants.PUBLISH_NONE);
        definition.setLockVersion(0);
        definitionMapper.insert(definition);
        return definition.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateDefinition(Long id, WfDefinitionDTO dto) {
        WfDefinition definition = requireDefinition(id);
        checkProcessKey(dto.getProcessKey(), id);
        requireCategory(dto.getCategoryId());
        fillDefinition(definition, dto);
        if (definition.getCurrentVersion() != null && definition.getCurrentVersion() > 0) {
            definition.setPublishStatus(WfConstants.PUBLISH_DIRTY);
        }
        requireUpdated(definitionMapper.updateById(definition));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteDefinition(Long id) {
        WfDefinition definition = requireDefinition(id);
        if (definition.getCurrentVersion() != null && definition.getCurrentVersion() > 0) {
            throw new ServiceException("已发布流程不能删除，请先停用");
        }
        definitionMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long publish(Long id, String versionDesc) {
        WfDefinition definition = requireDefinition(id);
        if (!StringUtils.hasText(definition.getDraftConfig())) {
            throw new ServiceException("请先保存流程配置");
        }
        graphParser.parse(definition.getDraftConfig());
        WfForm form = definition.getFormId() == null ? null : formMapper.selectById(definition.getFormId());
        LoginUser login = SecurityUtils.getLoginUser();
        int next = (definition.getCurrentVersion() == null ? 0 : definition.getCurrentVersion()) + 1;
        WfDefinitionVersion version = new WfDefinitionVersion();
        version.setDefinitionId(definition.getId());
        version.setVersionNo(next);
        version.setProcessKey(definition.getProcessKey());
        version.setProcessName(definition.getProcessName());
        version.setProcessConfig(definition.getDraftConfig());
        version.setFormType(definition.getFormType());
        version.setFormId(definition.getFormId());
        version.setFormSnapshot(form == null ? null : buildFormSnapshot(form));
        version.setBusinessType(definition.getBusinessType());
        version.setStartScope(definition.getStartScope() == null ? WfConstants.SCOPE_ALL : definition.getStartScope());
        version.setStartScopeConfig(definition.getStartScopeConfig());
        version.setAdvancedConfig(definition.getAdvancedConfig());
        version.setSchemaVersion(2);
        version.setVersionDesc(versionDesc);
        version.setPublishUserId(login == null ? 0L : login.getUserId());
        version.setPublishUserName(login == null ? "system" : login.getUsername());
        version.setPublishTime(LocalDateTime.now());
        version.setCreateTime(LocalDateTime.now());
        versionMapper.insert(version);
        definition.setCurrentVersion(next);
        definition.setCurrentVersionId(version.getId());
        definition.setPublishStatus(WfConstants.PUBLISH_DONE);
        definition.setPublishTime(LocalDateTime.now());
        requireUpdated(definitionMapper.updateById(definition));
        return version.getId();
    }

    public List<WfDefinitionVersionVO> versions(Long definitionId) {
        requireDefinition(definitionId);
        List<WfDefinitionVersion> versions = versionMapper.selectList(new LambdaQueryWrapper<WfDefinitionVersion>()
                .eq(WfDefinitionVersion::getDefinitionId, definitionId)
                .orderByDesc(WfDefinitionVersion::getVersionNo));
        List<WfDefinitionVersionVO> list = new ArrayList<WfDefinitionVersionVO>();
        for (WfDefinitionVersion version : versions) {
            list.add(WfDefinitionVersionVO.from(version));
        }
        return list;
    }

    private String buildFormSnapshot(WfForm form) {
        Map<String, Object> snapshot = new LinkedHashMap<String, Object>();
        Object schema = wfJson.readValue(form.getFormSchema());
        if (schema instanceof Map) {
            snapshot.putAll((Map<String, Object>) schema);
        } else {
            snapshot.put("fields", schema);
        }
        snapshot.put("schemaVersion", 2);
        snapshot.put("formVersion", form.getFormVersion());
        snapshot.put("formOptions", wfJson.readValue(form.getFormOptions()));
        snapshot.put("validateRules", wfJson.readValue(form.getValidateRules()));
        snapshot.put("defaultValues", wfJson.readValue(form.getDefaultValues()));
        return wfJson.write(snapshot);
    }

    private void fillCategory(WfCategory category, WfCategoryDTO dto) {
        category.setParentId(dto.getParentId() == null ? 0L : dto.getParentId());
        category.setCategoryName(dto.getCategoryName().trim());
        category.setCategoryCode(dto.getCategoryCode().trim());
        category.setIcon(dto.getIcon());
        category.setColor(dto.getColor());
        category.setSort(dto.getSort() == null ? 0 : dto.getSort());
        category.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        category.setDescription(dto.getDescription());
        category.setRemark(dto.getRemark() == null ? "" : dto.getRemark());
    }

    private void fillForm(WfForm form, WfFormDTO dto, boolean creating) {
        form.setFormName(dto.getFormName().trim());
        form.setFormKey(dto.getFormKey().trim());
        form.setFormType(dto.getFormType() == null ? WfConstants.FORM_DYNAMIC : dto.getFormType());
        formSchemaValidator.validateSchema(dto.getFormSchema());
        form.setFormSchema(wfJson.write(dto.getFormSchema()));
        form.setComponentPath(dto.getComponentPath());
        form.setBusinessType(dto.getBusinessType());
        form.setDescription(dto.getDescription());
        form.setSort(dto.getSort() == null ? 0 : dto.getSort());
        form.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        form.setRemark(dto.getRemark() == null ? "" : dto.getRemark());
        if (creating) {
            form.setFormVersion(1);
            form.setLockVersion(0);
        }
    }

    private void fillDefinition(WfDefinition definition, WfDefinitionDTO dto) {
        definition.setCategoryId(dto.getCategoryId());
        definition.setProcessName(dto.getProcessName().trim());
        definition.setProcessKey(dto.getProcessKey().trim());
        definition.setDescription(dto.getDescription());
        definition.setFormType(dto.getFormType() == null ? WfConstants.FORM_BUSINESS : dto.getFormType());
        definition.setFormId(dto.getFormId());
        definition.setBusinessType(dto.getBusinessType());
        if (dto.getDraftConfig() != null) {
            String json = wfJson.write(dto.getDraftConfig());
            graphParser.parse(json);
            definition.setDraftConfig(json);
        }
        definition.setStartScope(dto.getStartScope() == null ? WfConstants.SCOPE_ALL : dto.getStartScope());
        definition.setStartScopeConfig(wfJson.write(dto.getStartScopeConfig()));
        definition.setAdvancedConfig(wfJson.write(dto.getAdvancedConfig()));
        definition.setSort(dto.getSort() == null ? 0 : dto.getSort());
        definition.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        definition.setRemark(dto.getRemark() == null ? "" : dto.getRemark());
    }

    private void checkCategoryCode(String code, Long excludeId) {
        LambdaQueryWrapper<WfCategory> wrapper = new LambdaQueryWrapper<WfCategory>().eq(WfCategory::getCategoryCode, code.trim());
        if (excludeId != null) {
            wrapper.ne(WfCategory::getId, excludeId);
        }
        Long count = categoryMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new ServiceException("分类编码已存在");
        }
    }

    private void checkFormKey(String key, Long excludeId) {
        LambdaQueryWrapper<WfForm> wrapper = new LambdaQueryWrapper<WfForm>().eq(WfForm::getFormKey, key.trim());
        if (excludeId != null) {
            wrapper.ne(WfForm::getId, excludeId);
        }
        Long count = formMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new ServiceException("表单标识已存在");
        }
    }

    private void checkProcessKey(String key, Long excludeId) {
        LambdaQueryWrapper<WfDefinition> wrapper = new LambdaQueryWrapper<WfDefinition>().eq(WfDefinition::getProcessKey, key.trim());
        if (excludeId != null) {
            wrapper.ne(WfDefinition::getId, excludeId);
        }
        Long count = definitionMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new ServiceException("流程标识已存在");
        }
    }

    private WfCategory requireCategory(Long id) {
        WfCategory category = categoryMapper.selectById(id);
        if (category == null) {
            throw new ServiceException("流程分类不存在");
        }
        return category;
    }

    private void requireUpdated(int updated) {
        if (updated <= 0) {
            throw new ServiceException("数据已被修改，请刷新后重试");
        }
    }
}
