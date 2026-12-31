package com.example.permission.modules.system.org.controller;

import com.example.permission.common.core.R;
import com.example.permission.modules.system.org.dto.UserOrgDTO;
import com.example.permission.modules.system.org.service.OrgService;
import com.example.permission.modules.system.org.vo.UserOrgVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "02-用户管理")
@RestController
@RequestMapping("/system/users")
@RequiredArgsConstructor
public class UserOrgController {

    private final OrgService orgService;

    @GetMapping("/{id}/organization")
    @PreAuthorize("@ss.hasPermi('system:user:query')")
    public R<UserOrgVO> organization(@PathVariable Long id) {
        return R.ok(orgService.userOrg(id));
    }

    @PutMapping("/{id}/organization")
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    public R<Void> save(@PathVariable Long id, @RequestBody UserOrgDTO dto) {
        orgService.saveUserOrg(id, dto);
        return R.ok();
    }
}
