package com.example.permission.modules.system.user.service;

import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.config.service.ConfigService;
import com.example.permission.modules.system.menu.mapper.MenuMapper;
import com.example.permission.modules.system.role.entity.SysRole;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.system.user.dto.AssignRoleDTO;
import com.example.permission.modules.system.user.dto.UserUpdateDTO;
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

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceRoleGrantTest {

    private UserMapper userMapper;
    private RoleMapper roleMapper;
    private MenuMapper menuMapper;
    private UserService userService;

    @BeforeEach
    void setUp() {
        userMapper = mock(UserMapper.class);
        roleMapper = mock(RoleMapper.class);
        menuMapper = mock(MenuMapper.class);
        userService = new UserService(
                userMapper,
                roleMapper,
                menuMapper,
                mock(PasswordEncoder.class),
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
    void shouldRejectAssigningRoleBeyondOwnPermissions() {
        loginAs(8L, Arrays.asList("system:user:list", "system:user:assignRole"));
        SysUser target = user(9L, "alice");
        when(userMapper.selectById(9L)).thenReturn(target);
        when(roleMapper.selectBatchIds(Collections.singletonList(3L)))
                .thenReturn(Collections.singletonList(role(3L, "power")));
        when(menuMapper.selectPermsByRoleId(3L))
                .thenReturn(Arrays.asList("system:user:list", "system:user:resetPwd"));

        AssignRoleDTO dto = new AssignRoleDTO();
        dto.setRoleIds(Collections.singletonList(3L));

        ServiceException ex = assertThrows(ServiceException.class, () -> userService.assignRoles(9L, dto));
        assertEquals(403, ex.getCode());
        verify(roleMapper, never()).insertUserRoles(any(), any());
    }

    @Test
    void shouldRejectNonAdminEditingBuiltInAdmin() {
        loginAs(8L, Collections.singletonList("system:user:edit"));
        when(userMapper.selectById(1L)).thenReturn(user(1L, "admin"));

        UserUpdateDTO dto = new UserUpdateDTO();
        dto.setNickname("被改超管");

        ServiceException ex = assertThrows(ServiceException.class, () -> userService.update(1L, dto));
        assertEquals(403, ex.getCode());
        verify(userMapper, never()).updateById(any());
    }

    private void loginAs(Long userId, java.util.List<String> permissions) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("operator");
        loginUser.setRoles(Collections.singletonList("editor"));
        loginUser.setPermissions(permissions);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities()));
    }

    private SysUser user(Long id, String username) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setNickname(username);
        return user;
    }

    private SysRole role(Long id, String roleKey) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setRoleKey(roleKey);
        role.setStatus(0);
        return role;
    }
}
