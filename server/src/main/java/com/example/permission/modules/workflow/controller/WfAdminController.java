package com.example.permission.modules.workflow.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.workflow.dto.WfActionDTO;
import com.example.permission.modules.workflow.dto.WfCategoryDTO;
import com.example.permission.modules.workflow.dto.WfDefinitionDTO;
import com.example.permission.modules.workflow.dto.WfFormDTO;
import com.example.permission.modules.workflow.dto.WfPageQuery;
import com.example.permission.modules.workflow.dto.WfPublishDTO;
import com.example.permission.modules.workflow.entity.WfCategory;
import com.example.permission.modules.workflow.entity.WfDefinition;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.entity.WfForm;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.service.WfAdminService;
import com.example.permission.modules.workflow.service.WfEngineService;
import com.example.permission.modules.workflow.service.WfQueryService;
import com.example.permission.modules.workflow.vo.WfDetailVO;
import com.example.permission.modules.workflow.vo.WfOptionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "20-流程管理")
@RestController
@RequestMapping("/workflow/admin")
@RequiredArgsConstructor
public class WfAdminController {

    private final WfAdminService adminService;
    private final WfQueryService queryService;
    private final WfEngineService engineService;

    @GetMapping("/categories")
    @PreAuthorize("@ss.hasPermi('workflow:category:list')")
    public R<List<WfCategory>> categories() {
        return R.ok(adminService.categories());
    }

    @PostMapping("/categories")
    @PreAuthorize("@ss.hasPermi('workflow:category:add')")
    @OperLog(title = "流程分类", businessType = Constants.BUSINESS_INSERT)
    public R<Long> addCategory(@Validated @RequestBody WfCategoryDTO dto) {
        return R.ok(adminService.addCategory(dto));
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:category:edit')")
    @OperLog(title = "流程分类", businessType = Constants.BUSINESS_UPDATE)
    public R<Void> updateCategory(@PathVariable Long id, @Validated @RequestBody WfCategoryDTO dto) {
        adminService.updateCategory(id, dto);
        return R.ok();
    }

    @DeleteMapping("/categories/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:category:remove')")
    @OperLog(title = "流程分类", businessType = Constants.BUSINESS_DELETE)
    public R<Void> deleteCategory(@PathVariable Long id) {
        adminService.deleteCategory(id);
        return R.ok();
    }

    @GetMapping("/forms")
    @PreAuthorize("@ss.hasPermi('workflow:form:list')")
    public R<PageResult<WfForm>> forms(@Validated WfPageQuery query) {
        return R.ok(adminService.formPage(query));
    }

    @GetMapping("/forms/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:form:query')")
    public R<WfForm> formDetail(@PathVariable Long id) {
        return R.ok(adminService.formDetail(id));
    }

    @PostMapping("/forms")
    @PreAuthorize("@ss.hasPermi('workflow:form:add')")
    @OperLog(title = "流程表单", businessType = Constants.BUSINESS_INSERT)
    public R<Long> addForm(@Validated @RequestBody WfFormDTO dto) {
        return R.ok(adminService.addForm(dto));
    }

    @PutMapping("/forms/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:form:edit')")
    @OperLog(title = "流程表单", businessType = Constants.BUSINESS_UPDATE)
    public R<Void> updateForm(@PathVariable Long id, @Validated @RequestBody WfFormDTO dto) {
        adminService.updateForm(id, dto);
        return R.ok();
    }

    @DeleteMapping("/forms/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:form:remove')")
    @OperLog(title = "流程表单", businessType = Constants.BUSINESS_DELETE)
    public R<Void> deleteForm(@PathVariable Long id) {
        adminService.deleteForm(id);
        return R.ok();
    }

    @GetMapping("/definitions")
    @PreAuthorize("@ss.hasPermi('workflow:definition:list')")
    public R<PageResult<WfDefinition>> definitions(@Validated WfPageQuery query) {
        return R.ok(adminService.definitionPage(query));
    }

    @GetMapping("/definitions/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:definition:query')")
    public R<WfDefinition> definitionDetail(@PathVariable Long id) {
        return R.ok(adminService.definitionDetail(id));
    }

    @PostMapping("/definitions")
    @PreAuthorize("@ss.hasPermi('workflow:definition:add')")
    @OperLog(title = "流程定义", businessType = Constants.BUSINESS_INSERT)
    public R<Long> addDefinition(@Validated @RequestBody WfDefinitionDTO dto) {
        return R.ok(adminService.addDefinition(dto));
    }

    @PutMapping("/definitions/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:definition:edit')")
    @OperLog(title = "流程定义", businessType = Constants.BUSINESS_UPDATE)
    public R<Void> updateDefinition(@PathVariable Long id, @Validated @RequestBody WfDefinitionDTO dto) {
        adminService.updateDefinition(id, dto);
        return R.ok();
    }

    @DeleteMapping("/definitions/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:definition:remove')")
    @OperLog(title = "流程定义", businessType = Constants.BUSINESS_DELETE)
    public R<Void> deleteDefinition(@PathVariable Long id) {
        adminService.deleteDefinition(id);
        return R.ok();
    }

    @PostMapping("/definitions/{id}/publish")
    @PreAuthorize("@ss.hasPermi('workflow:definition:publish')")
    @OperLog(title = "流程定义", businessType = Constants.BUSINESS_UPDATE)
    public R<Long> publish(@PathVariable Long id, @RequestBody(required = false) WfPublishDTO dto) {
        return R.ok(adminService.publish(id, dto == null ? null : dto.getVersionDesc()));
    }

    @GetMapping("/definitions/{id}/versions")
    @PreAuthorize("@ss.hasPermi('workflow:definition:query')")
    public R<List<WfDefinitionVersion>> versions(@PathVariable Long id) {
        return R.ok(adminService.versions(id));
    }

    @GetMapping("/instances")
    @PreAuthorize("@ss.hasPermi('workflow:instance:list')")
    public R<PageResult<WfInstance>> instances(@Validated WfPageQuery query) {
        return R.ok(queryService.instances(query));
    }

    @GetMapping("/instances/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:instance:query')")
    public R<WfDetailVO> instanceDetail(@PathVariable Long id) {
        return R.ok(queryService.detail(id));
    }

    @PostMapping("/instances/{id}/terminate")
    @PreAuthorize("@ss.hasPermi('workflow:instance:terminate')")
    @OperLog(title = "流程实例", businessType = Constants.BUSINESS_UPDATE)
    public R<Void> terminate(@PathVariable Long id, @RequestBody WfActionDTO dto) {
        engineService.terminate(id, dto);
        return R.ok();
    }

    @Operation(summary = "流程设计可选用户")
    @GetMapping("/options/users")
    @PreAuthorize("@ss.hasPermi('workflow:definition:edit')")
    public R<List<WfOptionVO>> users() {
        return R.ok(queryService.userOptions());
    }

    @Operation(summary = "流程设计可选角色")
    @GetMapping("/options/roles")
    @PreAuthorize("@ss.hasPermi('workflow:definition:edit')")
    public R<List<WfOptionVO>> roles() {
        return R.ok(queryService.roleAdminOptions());
    }
}
