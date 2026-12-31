package com.example.permission.modules.workflow.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.workflow.dto.WfActionDTO;
import com.example.permission.modules.workflow.dto.WfCategoryDTO;
import com.example.permission.modules.workflow.dto.WfDefinitionDTO;
import com.example.permission.modules.workflow.dto.WfFormDTO;
import com.example.permission.modules.workflow.dto.WfPageQuery;
import com.example.permission.modules.workflow.dto.WfPublishDTO;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.service.AssigneeResolver;
import com.example.permission.modules.workflow.service.RoleApplyService;
import com.example.permission.modules.workflow.service.WfAdminService;
import com.example.permission.modules.workflow.service.WfIncidentService;
import com.example.permission.modules.workflow.service.WfQueryService;
import com.example.permission.modules.workflow.service.WfTaskActionService;
import com.example.permission.modules.workflow.vo.WfCategoryVO;
import com.example.permission.modules.workflow.vo.WfDefinitionVO;
import com.example.permission.modules.workflow.vo.WfDefinitionVersionVO;
import com.example.permission.modules.workflow.vo.WfDetailVO;
import com.example.permission.modules.workflow.vo.WfFormVO;
import com.example.permission.modules.workflow.vo.WfIncidentVO;
import com.example.permission.modules.workflow.vo.WfInstanceVO;
import com.example.permission.modules.workflow.vo.WfOptionVO;
import com.example.permission.modules.workflow.vo.WfRoleGrantVO;
import com.example.permission.security.SecurityUtils;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Tag(name = "20-流程管理")
@RestController
@RequestMapping("/workflow/admin")
@RequiredArgsConstructor
public class WfAdminController {

    private final WfAdminService adminService;
    private final WfQueryService queryService;
    private final WfTaskActionService taskActionService;
    private final AssigneeResolver assigneeResolver;
    private final WfIncidentService incidentService;
    private final RoleApplyService roleApplyService;

    @GetMapping("/categories")
    @PreAuthorize("@ss.hasPermi('workflow:category:list')")
    public R<List<WfCategoryVO>> categories() {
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
    public R<PageResult<WfFormVO>> forms(@Validated WfPageQuery query) {
        return R.ok(adminService.formPage(query));
    }

    @GetMapping("/forms/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:form:query')")
    public R<WfFormVO> formDetail(@PathVariable Long id) {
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
    public R<PageResult<WfDefinitionVO>> definitions(@Validated WfPageQuery query) {
        return R.ok(adminService.definitionPage(query));
    }

    @GetMapping("/definitions/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:definition:query')")
    public R<WfDefinitionVO> definitionDetail(@PathVariable Long id) {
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
    public R<Long> publish(@PathVariable Long id, @Validated @RequestBody(required = false) WfPublishDTO dto) {
        return R.ok(adminService.publish(id, dto == null ? null : dto.getVersionDesc()));
    }

    @GetMapping("/definitions/{id}/versions")
    @PreAuthorize("@ss.hasPermi('workflow:definition:query')")
    public R<List<WfDefinitionVersionVO>> versions(@PathVariable Long id) {
        return R.ok(adminService.versions(id));
    }

    @GetMapping("/instances")
    @PreAuthorize("@ss.hasPermi('workflow:instance:list')")
    public R<PageResult<WfInstanceVO>> instances(@Validated WfPageQuery query) {
        return R.ok(queryService.instances(query));
    }

    @GetMapping("/instances/{id}")
    @PreAuthorize("@ss.hasPermi('workflow:instance:query')")
    public R<WfDetailVO> instanceDetail(@PathVariable Long id) {
        return R.ok(queryService.detail(id));
    }

    @PostMapping("/instances/{id}/terminate")
    @PreAuthorize("@ss.hasPermi('workflow:instance:terminate')")
    @OperLog(title = "流程实例", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> terminate(@PathVariable Long id, @Validated @RequestBody WfActionDTO dto) {
        taskActionService.terminate(id, dto);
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

    @PostMapping("/definitions/preview-assignees")
    @PreAuthorize("@ss.hasPermi('workflow:definition:edit')")
    public R<List<WfOptionVO>> preview(@RequestBody Map<String, Object> body) {
        ProcessNode node = new ProcessNode();
        node.setAssigneeType(String.valueOf(body.get("assigneeType")));
        if (body.get("deptId") != null) {
            node.setDeptId(Long.valueOf(String.valueOf(body.get("deptId"))));
        }
        if (body.get("postId") != null) {
            node.setPostId(Long.valueOf(String.valueOf(body.get("postId"))));
        }
        if (body.get("leaderLevel") != null) {
            node.setLeaderLevel(Integer.valueOf(String.valueOf(body.get("leaderLevel"))));
        }
        Long starterId = body.get("starterId") == null ? 1L : Long.valueOf(String.valueOf(body.get("starterId")));
        List<SysUser> users = assigneeResolver.preview(node, starterId);
        List<WfOptionVO> list = new ArrayList<WfOptionVO>();
        for (SysUser user : users) {
            WfOptionVO vo = new WfOptionVO();
            vo.setId(user.getId());
            vo.setName(user.getNickname() == null ? user.getUsername() : user.getNickname());
            vo.setExtra(user.getUsername());
            list.add(vo);
        }
        return R.ok(list);
    }

    @GetMapping("/incidents")
    @PreAuthorize("@ss.hasPermi('workflow:incident:list')")
    public R<PageResult<WfIncidentVO>> incidents(@Validated WfPageQuery query) {
        return R.ok(incidentService.page(query));
    }

    @PostMapping("/incidents/{id}/claim")
    @PreAuthorize("@ss.hasPermi('workflow:incident:handle')")
    @OperLog(title = "流程异常", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> claim(@PathVariable Long id) {
        incidentService.claim(id);
        return R.ok();
    }

    @PostMapping("/incidents/{id}/retry")
    @PreAuthorize("@ss.hasPermi('workflow:incident:handle')")
    @OperLog(title = "流程异常", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> retry(@PathVariable Long id) {
        taskActionService.retryIncident(id);
        return R.ok();
    }

    @PostMapping("/incidents/{id}/close")
    @PreAuthorize("@ss.hasPermi('workflow:incident:handle')")
    @OperLog(title = "流程异常", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> close(@PathVariable Long id, @Validated @RequestBody WfActionDTO dto) {
        incidentService.close(id, dto == null ? null : dto.getReason());
        return R.ok();
    }

    @GetMapping("/grants")
    @PreAuthorize("@ss.hasPermi('workflow:grant:list')")
    public R<PageResult<WfRoleGrantVO>> grants(@Validated WfPageQuery query) {
        return R.ok(roleApplyService.page(query));
    }

    @PostMapping("/grants/{id}/revoke")
    @PreAuthorize("@ss.hasPermi('workflow:grant:revoke')")
    @OperLog(title = "临时授权", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> revokeGrant(@PathVariable Long id, @Validated @RequestBody(required = false) WfActionDTO dto) {
        roleApplyService.revoke(id, dto == null ? null : dto.getReason(), SecurityUtils.getUserId());
        return R.ok();
    }
}
