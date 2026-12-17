package com.example.permission.modules.system.profile.controller;

import com.example.permission.common.core.R;
import com.example.permission.modules.system.profile.dto.ProfileUpdateDTO;
import com.example.permission.modules.system.profile.dto.UpdatePasswordDTO;
import com.example.permission.modules.system.profile.service.ProfileService;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.system.user.vo.UserVO;
import com.example.permission.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "06-个人中心")
@RestController
@RequestMapping("/system/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;
    private final UserMapper userMapper;

    @Operation(summary = "个人资料")
    @GetMapping
    public R<UserVO> profile() {
        SysUser user = userMapper.selectById(SecurityUtils.getUserId());
        UserVO vo = new UserVO();
        if (user != null) {
            BeanUtils.copyProperties(user, vo);
        }
        return R.ok(vo);
    }

    @Operation(summary = "修改个人资料")
    @PutMapping
    public R<Void> updateProfile(@Validated @RequestBody ProfileUpdateDTO dto) {
        profileService.updateProfile(dto);
        return R.ok();
    }

    @Operation(summary = "修改个人密码（成功后需重新登录）")
    @PutMapping("/password")
    public R<Void> updatePassword(@Validated @RequestBody UpdatePasswordDTO dto) {
        profileService.updatePassword(dto);
        return R.ok();
    }
}
