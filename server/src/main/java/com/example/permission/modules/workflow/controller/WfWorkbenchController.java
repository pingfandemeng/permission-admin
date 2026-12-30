package com.example.permission.modules.workflow.controller;

import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.workflow.dto.WfActionDTO;
import com.example.permission.modules.workflow.dto.WfPageQuery;
import com.example.permission.modules.workflow.dto.WfStartDTO;
import com.example.permission.modules.workflow.entity.WfCc;
import com.example.permission.modules.workflow.entity.WfDefinition;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfMessage;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.service.WfEngineService;
import com.example.permission.modules.workflow.service.WfMessageService;
import com.example.permission.modules.workflow.service.WfQueryService;
import com.example.permission.modules.workflow.vo.WfDetailVO;
import com.example.permission.modules.workflow.vo.WfOptionVO;
import com.example.permission.modules.workflow.vo.WfSummaryVO;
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

    private final WfQueryService queryService;
    private final WfEngineService engineService;
    private final WfMessageService messageService;

    @GetMapping("/summary")
    public R<WfSummaryVO> summary() {
        return R.ok(queryService.summary());
    }

    @GetMapping("/definitions/startable")
    @PreAuthorize("@ss.hasPermi('workflow:instance:start')")
    public R<List<WfDefinition>> startable() {
        return R.ok(queryService.startable());
    }

    @GetMapping("/definitions/{id}/start-form")
    @PreAuthorize("@ss.hasPermi('workflow:instance:start')")
    public R<WfDefinition> startForm(@PathVariable Long id) {
        return R.ok(queryService.startForm(id));
    }

    @PostMapping("/instances")
    @PreAuthorize("@ss.hasPermi('workflow:instance:start')")
    public R<Long> start(@Validated @RequestBody WfStartDTO dto) {
        return R.ok(engineService.start(dto));
    }

    @GetMapping("/tasks/todo")
    @PreAuthorize("@ss.hasPermi('workflow:task:todo')")
    public R<PageResult<WfTask>> todo(@Validated WfPageQuery query) {
        return R.ok(queryService.todo(query));
    }

    @GetMapping("/tasks/done")
    @PreAuthorize("@ss.hasPermi('workflow:task:done')")
    public R<PageResult<WfTask>> done(@Validated WfPageQuery query) {
        return R.ok(queryService.done(query));
    }

    @PostMapping("/tasks/{id}/approve")
    @PreAuthorize("@ss.hasPermi('workflow:task:approve')")
    public R<Void> approve(@PathVariable Long id, @RequestBody(required = false) WfActionDTO dto) {
        engineService.approve(id, dto == null ? new WfActionDTO() : dto);
        return R.ok();
    }

    @PostMapping("/tasks/{id}/reject")
    @PreAuthorize("@ss.hasPermi('workflow:task:reject')")
    public R<Void> reject(@PathVariable Long id, @RequestBody WfActionDTO dto) {
        engineService.reject(id, dto);
        return R.ok();
    }

    @GetMapping("/instances/mine")
    @PreAuthorize("@ss.hasPermi('workflow:instance:mine')")
    public R<PageResult<WfInstance>> mine(@Validated WfPageQuery query) {
        return R.ok(queryService.mine(query));
    }

    @GetMapping("/instances/{id}")
    public R<WfDetailVO> detail(@PathVariable Long id) {
        return R.ok(queryService.detail(id));
    }

    @PostMapping("/instances/{id}/withdraw")
    @PreAuthorize("@ss.hasPermi('workflow:instance:withdraw')")
    public R<Void> withdraw(@PathVariable Long id, @RequestBody(required = false) WfActionDTO dto) {
        engineService.withdraw(id, dto);
        return R.ok();
    }

    @GetMapping("/cc/mine")
    @PreAuthorize("@ss.hasPermi('workflow:cc:list')")
    public R<PageResult<WfCc>> ccMine(@Validated WfPageQuery query) {
        return R.ok(queryService.ccMine(query));
    }

    @PostMapping("/cc/{id}/read")
    @PreAuthorize("@ss.hasPermi('workflow:cc:list')")
    public R<Void> readCc(@PathVariable Long id) {
        queryService.readCc(id);
        return R.ok();
    }

    @GetMapping("/messages")
    public R<List<WfMessage>> messages() {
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
        return R.ok(queryService.roleOptions());
    }
}
