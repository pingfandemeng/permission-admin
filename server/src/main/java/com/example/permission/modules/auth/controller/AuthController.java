package com.example.permission.modules.auth.controller;

import com.example.permission.common.core.R;
import com.example.permission.modules.auth.dto.LoginBody;
import com.example.permission.modules.auth.service.AuthService;
import com.example.permission.modules.auth.service.CaptchaService;
import com.example.permission.modules.auth.service.RateLimitService;
import com.example.permission.security.ClientInfoHelper;
import com.example.permission.modules.auth.vo.CaptchaVO;
import com.example.permission.modules.auth.vo.LoginVO;
import com.example.permission.modules.auth.vo.MeVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

/**
 * 认证接口：登录、登出、验证码、当前用户信息
 */
@Tag(name = "01-认证")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final CaptchaService captchaService;
    private final RateLimitService rateLimitService;

    @Operation(summary = "登录")
    @PostMapping("/login")
    public R<LoginVO> login(@Validated @RequestBody LoginBody body, HttpServletRequest request) {
        return R.ok(authService.login(body, request));
    }

    @Operation(summary = "登出")
    @PostMapping("/logout")
    public R<Void> logout() {
        authService.logout();
        return R.ok();
    }

    @Operation(summary = "获取图形验证码")
    @GetMapping("/captcha")
    public R<CaptchaVO> captcha(HttpServletRequest request) {
        // 验证码接口按 IP 限流，防止脚本刷图片
        rateLimitService.checkCaptcha(ClientInfoHelper.getClientIp(request));
        return R.ok(captchaService.generate());
    }

    @Operation(summary = "当前用户信息（资料+角色+权限+菜单树）")
    @GetMapping("/me")
    public R<MeVO> me() {
        return R.ok(authService.me());
    }
}
