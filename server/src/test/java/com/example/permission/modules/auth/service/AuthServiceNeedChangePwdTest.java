package com.example.permission.modules.auth.service;

import com.example.permission.modules.system.user.entity.SysUser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceNeedChangePwdTest {

    private final AuthService authService = new AuthService(
            null, null, null, null, null, null, null, null, null, null, null, null);

    @Test
    void shouldRequirePasswordChangeForMarkedUser() {
        SysUser user = new SysUser();
        user.setId(8L);
        user.setUsername("alice");
        user.setNeedChangePwd(1);
        assertTrue(authService.needChangePwd(user));
    }

    @Test
    void shouldExemptAdminAndUnmarkedUser() {
        SysUser admin = new SysUser();
        admin.setId(1L);
        admin.setUsername("admin");
        admin.setNeedChangePwd(1);
        assertFalse(authService.needChangePwd(admin));

        SysUser normal = new SysUser();
        normal.setId(9L);
        normal.setUsername("bob");
        normal.setNeedChangePwd(0);
        assertFalse(authService.needChangePwd(normal));
        assertFalse(authService.needChangePwd(null));
    }
}
