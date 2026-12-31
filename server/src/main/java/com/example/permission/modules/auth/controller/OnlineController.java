package com.example.permission.modules.auth.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.R;
import com.example.permission.modules.auth.service.OnlineUserService;
import com.example.permission.modules.auth.vo.OnlineUserVO;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.security.JwtTokenProvider;
import com.example.permission.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 在线用户会话管理
 */
@Tag(name = "09-在线用户")
@RestController
@RequestMapping("/system/online")
@RequiredArgsConstructor
public class OnlineController {

    private final OnlineUserService onlineUserService;
    private final JwtTokenProvider jwtTokenProvider;

    @Operation(summary = "在线会话列表")
    @PreAuthorize("@ss.hasPermi('monitor:online:list')")
    @GetMapping
    public R<List<OnlineUserVO>> list() {
        List<OnlineUserVO> list = onlineUserService.list();
        // 标记当前请求所在的会话
        String currentToken = SecurityUtils.getToken();
        String currentJti = null;
        if (currentToken != null) {
            io.jsonwebtoken.Claims claims = jwtTokenProvider.parse(currentToken);
            if (claims != null) {
                currentJti = claims.getId();
            }
        }
        for (OnlineUserVO vo : list) {
            vo.setCurrent(currentJti != null && currentJti.equals(vo.getTokenId()));
        }
        return R.ok(list);
    }

    @Operation(summary = "强制下线指定会话（tokenId）")
    @PreAuthorize("@ss.hasPermi('monitor:online:forceLogout')")
    @OperLog(title = "在线用户", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/{tokenId}")
    public R<Void> forceLogout(@PathVariable String tokenId) {
        Long userId = onlineUserService.forceLogout(tokenId);
        if (userId == null) {
            return R.fail("会话不存在或已失效");
        }
        return R.ok();
    }
}
