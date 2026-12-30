package com.example.permission.modules.system.role.service;

import com.example.permission.modules.system.menu.mapper.MenuMapper;
import com.example.permission.modules.system.menu.mapper.MenuQueryHelper;
import com.example.permission.modules.system.role.entity.SysRole;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.system.role.vo.RoleVO;
import com.example.permission.security.LoginUser;
import com.example.permission.security.TokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoleServiceOptionsTest {

    private RoleMapper roleMapper;
    private RoleService roleService;

    @BeforeEach
    void setUp() {
        roleMapper = mock(RoleMapper.class);
        roleService = new RoleService(
                roleMapper,
                mock(MenuMapper.class),
                mock(MenuQueryHelper.class),
                mock(TokenService.class));
        when(roleMapper.selectList(any())).thenReturn(Arrays.asList(role(1L, "admin"), role(2L, "common")));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldHideAdminRoleFromNonAdmin() {
        loginAs(8L, Collections.singletonList("editor"));

        List<String> keys = roleService.options().stream().map(RoleVO::getRoleKey).collect(Collectors.toList());

        assertEquals(Collections.singletonList("common"), keys);
        assertFalse(keys.contains("admin"));
    }

    @Test
    void shouldKeepAdminRoleForSuperAdmin() {
        loginAs(1L, Collections.singletonList("admin"));

        List<String> keys = roleService.options().stream().map(RoleVO::getRoleKey).collect(Collectors.toList());

        assertEquals(Arrays.asList("admin", "common"), keys);
    }

    private void loginAs(Long userId, List<String> roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("tester");
        loginUser.setRoles(roles);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities()));
    }

    private SysRole role(Long id, String roleKey) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setRoleKey(roleKey);
        role.setRoleName(roleKey);
        role.setStatus(0);
        return role;
    }
}
