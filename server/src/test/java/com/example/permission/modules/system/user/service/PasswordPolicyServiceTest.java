package com.example.permission.modules.system.user.service;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.config.service.ConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PasswordPolicyServiceTest {

    private PasswordPolicyService passwordPolicyService;

    @BeforeEach
    void setUp() {
        ConfigService configService = mock(ConfigService.class);
        when(configService.getInt(eq(Constants.CFG_PASSWORD_MAX_LENGTH), anyInt())).thenReturn(64);
        passwordPolicyService = new PasswordPolicyService(configService);
    }

    @Test
    void shouldAcceptStrongPassword() {
        assertDoesNotThrow(() -> passwordPolicyService.validate("Abcd@12345", "alice"));
    }

    @Test
    void shouldRejectWeakOrTrivialPasswords() {
        assertThrows(ServiceException.class, () -> passwordPolicyService.validate("123456", "alice"));
        assertThrows(ServiceException.class, () -> passwordPolicyService.validate("abcdef", "alice"));
        assertThrows(ServiceException.class, () -> passwordPolicyService.validate("aaaaaa", "alice"));
        assertThrows(ServiceException.class, () -> passwordPolicyService.validate("admin@123", "alice"));
    }

    @Test
    void shouldRejectPasswordContainingUsername() {
        assertThrows(ServiceException.class, () -> passwordPolicyService.validate("xxAlice123!", "alice"));
    }

    @Test
    void shouldRejectInvalidLengthOrWhitespace() {
        assertThrows(ServiceException.class, () -> passwordPolicyService.validate("Ab1!", "alice"));
        assertThrows(ServiceException.class, () -> passwordPolicyService.validate("Abcd 12345", "alice"));
        assertThrows(ServiceException.class, () -> passwordPolicyService.validate("", "alice"));
        assertThrows(ServiceException.class, () -> passwordPolicyService.validate(null, "alice"));
    }
}
