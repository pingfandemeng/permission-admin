package com.example.permission.modules.system.profile.service;

import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.auth.service.AuthService;
import com.example.permission.modules.system.profile.dto.ProfileUpdateDTO;
import com.example.permission.modules.system.profile.dto.UpdatePasswordDTO;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.system.user.service.PasswordPolicyService;
import com.example.permission.security.SecurityUtils;
import com.example.permission.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 个人中心业务
 */
@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final PasswordPolicyService passwordPolicyService;
    private final AuthService authService;

    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(ProfileUpdateDTO dto) {
        Long userId = requireUserId();
        SysUser user = new SysUser();
        user.setId(userId);
        user.setNickname(dto.getNickname().trim());
        if (dto.getEmail() != null) {
            user.setEmail(dto.getEmail().trim());
        }
        if (dto.getPhone() != null) {
            user.setPhone(dto.getPhone().trim());
        }
        userMapper.updateById(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updatePassword(UpdatePasswordDTO dto) {
        Long userId = requireUserId();
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new ServiceException("用户不存在");
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new ServiceException("原密码不正确");
        }
        if (passwordEncoder.matches(dto.getNewPassword(), user.getPassword())) {
            throw new ServiceException("新密码不能与原密码相同");
        }
        // 统一密码策略（长度/弱口令/不能含用户名等）
        passwordPolicyService.validate(dto.getNewPassword(), user.getUsername());
        SysUser update = new SysUser();
        update.setId(userId);
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        update.setPwdUpdateTime(LocalDateTime.now());
        update.setNeedChangePwd(0);
        userMapper.updateById(update);
        // 改密后强制重新登录，旧 token 立即失效
        tokenService.kickOutUser(userId);
    }

    private Long requireUserId() {
        Long userId = SecurityUtils.getUserId();
        if (userId == null) {
            throw new ServiceException(401, "未登录或登录已过期");
        }
        return userId;
    }
}
