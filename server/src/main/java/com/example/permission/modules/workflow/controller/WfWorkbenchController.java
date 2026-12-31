package com.example.permission.modules.workflow.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.workflow.dto.WfActionDTO;
import com.example.permission.modules.workflow.dto.WfCollabDTO;
import com.example.permission.modules.workflow.dto.WfDelegationDTO;
import com.example.permission.modules.workflow.dto.WfPageQuery;
import com.example.permission.modules.workflow.dto.WfResubmitDTO;
import com.example.permission.modules.workflow.dto.WfStartDTO;
import com.example.permission.modules.workflow.service.WfCollabService;
import com.example.permission.modules.workflow.service.WfDelegationService;
import com.example.permission.modules.workflow.service.WfDetailAssembler;
import com.example.permission.modules.workflow.service.WfMessageService;
import com.example.permission.modules.workflow.service.WfOptionService;
import com.example.permission.modules.workflow.service.WfStartService;
import com.example.permission.modules.workflow.service.WfTaskActionService;
import com.example.permission.modules.workflow.service.WfWorkbenchQueryService;
import com.example.permission.modules.workflow.vo.WfCcVO;
import com.example.permission.modules.workflow.vo.WfDelegationVO;
import com.example.permission.modules.workflow.vo.WfDetailVO;
import com.example.permission.modules.workflow.vo.WfInstanceVO;
import com.example.permission.modules.workflow.vo.WfMessageVO;
import com.example.permission.modules.workflow.vo.WfOptionVO;
import com.example.permission.modules.workflow.vo.WfStartFormVO;
import com.example.permission.modules.workflow.vo.WfStartableVO;
import com.example.permission.modules.workflow.vo.WfSummaryVO;
import com.example.permission.modules.workflow.vo.WfTaskVO;
import com.example.permission.security.SecurityUtils;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "21-工作台")
@RestController
@RequestMapping("/workflow")
@RequiredArgsConstructor
public class WfWorkbenchController {

    private final WfWorkbenchQueryService queryService;
    private final WfDetailAssembler detailAssembler;
    private final WfOptionService optionService;
    private final WfStartService startService;
    private final WfTaskActionService taskActionService;
    private final WfCollabService collabService;
    private final WfMessageService messageService;
    private final WfDelegationService delegationService;

    @GetMapping("/summary")
    public R<WfSummaryVO> summary() {
        return R.ok(queryService.summary());
    }

    @GetMapping("/definitions/startable")
    @PreAuthorize("@ss.hasPermi('workflow:instance:start')")
    public R<List<WfStartableVO>> startable() {
        return R.ok(queryService.startable());
    }

    @GetMapping("/definitions/{id}/start-form")
    @PreAuthorize("@ss.hasPermi('workflow:instance:start')")
    public R<WfStartFormVO> startForm(@PathVariable Long id) {
        return R.ok(queryService.startFormView(id));
    }

    @PostMapping("/instances")
    @PreAuthorize("@ss.hasPermi('workflow:instance:start')")
    @OperLog(title = "流程审批", businessType = Constants.BUSINESS_APPROVE)
    public R<Long> start(@Validated @RequestBody WfStartDTO dto) {
        return R.ok(startService.start(dto));
    }

    @GetMapping("/tasks/todo")
    @PreAuthorize("@ss.hasPermi('workflow:task:todo')")
    public R<PageResult<WfTaskVO>> todo(@Validated WfPageQuery query) {
        return R.ok(queryService.todo(query));
    }

    @GetMapping("/tasks/done")
    @PreAuthorize("@ss.hasPermi('workflow:task:done')")
    public R<PageResult<WfTaskVO>> done(@Validated WfPageQuery query) {
        return R.ok(queryService.done(query));
    }

    @PostMapping("/tasks/{id}/approve")
    @PreAuthorize("@ss.hasPermi('workflow:task:approve')")
    @OperLog(title = "流程审批", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> approve(@PathVariable Long id, @Validated @RequestBody(required = false) WfActionDTO dto) {
        taskActionService.approve(id, dto == null ? new WfActionDTO() : dto);
        return R.ok();
    }

    @PostMapping("/tasks/{id}/reject")
    @PreAuthorize("@ss.hasPermi('workflow:task:reject')")
    @OperLog(title = "流程审批", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> reject(@PathVariable Long id, @Validated @RequestBody WfActionDTO dto) {
        taskActionService.reject(id, dto);
        return R.ok();
    }

    @GetMapping("/instances/mine")
    @PreAuthorize("@ss.hasPermi('workflow:instance:mine')")
    public R<PageResult<WfInstanceVO>> mine(@Validated WfPageQuery query) {
        return R.ok(queryService.mine(query));
    }

    @GetMapping("/instances/{id}")
    public R<WfDetailVO> detail(@PathVariable Long id) {
        return R.ok(detailAssembler.detail(id));
    }

    @PostMapping("/instances/{id}/withdraw")
    @PreAuthorize("@ss.hasPermi('workflow:instance:withdraw')")
    @OperLog(title = "流程审批", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> withdraw(@PathVariable Long id, @Validated @RequestBody(required = false) WfActionDTO dto) {
        taskActionService.withdraw(id, dto);
        return R.ok();
    }

    @PostMapping("/instances/{id}/resubmit")
    @PreAuthorize("@ss.hasPermi('workflow:instance:resubmit')")
    @OperLog(title = "流程审批", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> resubmit(@PathVariable Long id, @Validated @RequestBody(required = false) WfResubmitDTO dto) {
        startService.resubmit(id, dto == null ? new WfResubmitDTO() : dto);
        return R.ok();
    }

    @PostMapping("/instances/{id}/urge")
    @PreAuthorize("@ss.hasPermi('workflow:instance:urge')")
    @OperLog(title = "流程审批", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> urge(@PathVariable Long id, @Validated @RequestBody(required = false) WfActionDTO dto) {
        taskActionService.urge(id, dto);
        return R.ok();
    }

    @PostMapping("/tasks/{id}/return")
    @PreAuthorize("@ss.hasPermi('workflow:task:return')")
    @OperLog(title = "流程审批", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> returnTask(@PathVariable Long id, @Validated @RequestBody WfCollabDTO dto) {
        collabService.returnTask(id, dto);
        return R.ok();
    }

    @PostMapping("/tasks/{id}/transfer")
    @PreAuthorize("@ss.hasPermi('workflow:task:transfer')")
    @OperLog(title = "流程审批", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> transfer(@PathVariable Long id, @Validated @RequestBody WfCollabDTO dto) {
        collabService.transfer(id, dto);
        return R.ok();
    }

    @PostMapping("/tasks/{id}/add-sign")
    @PreAuthorize("@ss.hasPermi('workflow:task:addSign')")
    @OperLog(title = "流程审批", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> addSign(@PathVariable Long id, @Validated @RequestBody WfCollabDTO dto) {
        collabService.addSign(id, dto);
        return R.ok();
    }

    @GetMapping("/delegations")
    @PreAuthorize("@ss.hasPermi('workflow:delegation:manage')")
    public R<List<WfDelegationVO>> delegations() {
        return R.ok(delegationService.mine());
    }

    @PostMapping("/delegations")
    @PreAuthorize("@ss.hasPermi('workflow:delegation:manage')")
    @OperLog(title = "流程委托", businessType = Constants.BUSINESS_APPROVE)
    public R<Long> addDelegation(@Validated @RequestBody WfDelegationDTO dto) {
        return R.ok(delegationService.create(dto));
    }

    @PostMapping("/delegations/{id}/revoke")
    @PreAuthorize("@ss.hasPermi('workflow:delegation:manage')")
    @OperLog(title = "流程委托", businessType = Constants.BUSINESS_APPROVE)
    public R<Void> revokeDelegation(@PathVariable Long id) {
        delegationService.revoke(id);
        return R.ok();
    }

    @GetMapping("/options/users")
    @PreAuthorize("@ss.hasAnyPermi('workflow:task:transfer','workflow:task:addSign','workflow:delegation:manage','workflow:instance:start','workflow:definition:edit')")
    public R<List<WfOptionVO>> users() {
        return R.ok(optionService.userOptions());
    }

    @GetMapping("/cc/mine")
    @PreAuthorize("@ss.hasPermi('workflow:cc:list')")
    public R<PageResult<WfCcVO>> ccMine(@Validated WfPageQuery query) {
        return R.ok(queryService.ccMine(query));
    }

    @PostMapping("/cc/{id}/read")
    @PreAuthorize("@ss.hasPermi('workflow:cc:list')")
    public R<Void> readCc(@PathVariable Long id) {
        queryService.readCc(id);
        return R.ok();
    }

    @GetMapping("/messages")
    public R<List<WfMessageVO>> messages() {
        return R.ok(messageService.myMessages(SecurityUtils.getUserId()));
    }

    @PostMapping("/messages/{id}/read")
    public R<Void> readMessage(@PathVariable Long id) {
        messageService.markRead(id, SecurityUtils.getUserId());
        return R.ok();
    }

    @PostMapping("/messages/read-all")
    public R<Void> readAllMessages() {
        messageService.markAllRead(SecurityUtils.getUserId());
        return R.ok();
    }

    @GetMapping("/options/apply-roles")
    @PreAuthorize("@ss.hasPermi('workflow:instance:start')")
    public R<List<WfOptionVO>> applyRoles() {
        return R.ok(optionService.roleOptions());
    }
}
