package com.example.permission.modules.system.user.service;

import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.config.service.ConfigService;
import com.example.permission.modules.system.role.entity.SysRole;
import com.example.permission.modules.system.menu.mapper.MenuMapper;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.system.user.dto.ResetPasswordDTO;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityService;
import com.example.permission.security.TokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceResetPasswordTest {

    private UserMapper userMapper;
    private RoleMapper roleMapper;
    private UserService userService;

    @BeforeEach
    void setUp() {
        userMapper = mock(UserMapper.class);
        roleMapper = mock(RoleMapper.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        when(passwordEncoder.encode(any())).thenReturn("encoded");
        userService = new UserService(
                userMapper,
                roleMapper,
                mock(MenuMapper.class),
                passwordEncoder,
                mock(TokenService.class),
                mock(SecurityService.class),
                mock(PasswordPolicyService.class),
                mock(StringRedisTemplate.class),
                mock(ConfigService.class));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldRejectNonAdminResettingBuiltInAdmin() {
        loginAs(8L, "editor", Collections.singletonList("editor"));
        when(userMapper.selectById(1L)).thenReturn(user(1L, "admin"));
        when(roleMapper.selectRolesByUserId(1L)).thenReturn(Collections.singletonList(role("admin")));

        ResetPasswordDTO dto = new ResetPasswordDTO();
        dto.setPassword("Reset@12345");

        ServiceException ex = assertThrows(ServiceException.class, () -> userService.resetPassword(1L, dto));
        assertEquals(403, ex.getCode());
        verify(userMapper, never()).updateById(any());
    }

    @Test
    void shouldAllowAdminResettingNormalUser() {
        loginAs(1L, "admin", Collections.singletonList("admin"));
        when(userMapper.selectById(9L)).thenReturn(user(9L, "alice"));
        when(roleMapper.selectRolesByUserId(9L)).thenReturn(Collections.singletonList(role("common")));

        ResetPasswordDTO dto = new ResetPasswordDTO();
        dto.setPassword("Reset@12345");
        userService.resetPassword(9L, dto);

        verify(userMapper).updateById(any());
    }

    private void loginAs(Long userId, String username, java.util.List<String> roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername(username);
        loginUser.setRoles(roles);
        loginUser.setPermissions(Collections.singletonList("system:user:resetPwd"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities()));
    }

    private SysUser user(Long id, String username) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        return user;
    }

    private SysRole role(String roleKey) {
        SysRole role = new SysRole();
        role.setRoleKey(roleKey);
        return role;
    }
}
