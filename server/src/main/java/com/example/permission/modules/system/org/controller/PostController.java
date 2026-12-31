package com.example.permission.modules.system.org.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageQuery;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.system.org.dto.PostDTO;
import com.example.permission.modules.system.org.entity.SysPost;
import com.example.permission.modules.system.org.service.OrgService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "09-岗位管理")
@RestController
@RequestMapping("/system/posts")
@RequiredArgsConstructor
public class PostController {

    private final OrgService orgService;

    @GetMapping
    @PreAuthorize("@ss.hasPermi('system:post:list')")
    public R<PageResult<SysPost>> page(@Validated PageQuery query,
                                       @RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) Integer status) {
        return R.ok(orgService.postPage(query, keyword, status));
    }

    @GetMapping("/options")
    @PreAuthorize("@ss.hasAnyPermi('system:post:list','system:user:list','system:user:edit','workflow:instance:start','workflow:definition:edit')")
    public R<List<SysPost>> options() {
        return R.ok(orgService.postOptions());
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermi('system:post:add')")
    @OperLog(title = "岗位管理", businessType = Constants.BUSINESS_INSERT)
    public R<Long> add(@Validated @RequestBody PostDTO dto) {
        return R.ok(orgService.addPost(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:post:edit')")
    @OperLog(title = "岗位管理", businessType = Constants.BUSINESS_UPDATE)
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody PostDTO dto) {
        orgService.updatePost(id, dto);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:post:remove')")
    @OperLog(title = "岗位管理", businessType = Constants.BUSINESS_DELETE)
    public R<Void> delete(@PathVariable Long id) {
        orgService.deletePost(id);
        return R.ok();
    }
}
