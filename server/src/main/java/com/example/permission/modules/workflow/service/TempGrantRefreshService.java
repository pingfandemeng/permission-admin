package com.example.permission.modules.workflow.service;

import com.example.permission.common.constant.Constants;
import com.example.permission.modules.system.menu.mapper.MenuMapper;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.workflow.mapper.WfRoleGrantMapper;
import com.example.permission.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TempGrantRefreshService {

    private final UserMapper userMapper;
    private final MenuMapper menuMapper;
    private final WfRoleGrantMapper roleGrantMapper;

    public LoginUser refreshIfExpired(LoginUser loginUser) {
        if (loginUser == null || loginUser.getTempAuthExpireAt() == null) {
            return loginUser;
        }
        if (System.currentTimeMillis() < loginUser.getTempAuthExpireAt()) {
            return loginUser;
        }
        SysUser user = userMapper.selectById(loginUser.getUserId());
        if (user == null) {
            return loginUser;
        }
        LoginUser refreshed = new LoginUser();
        refreshed.setUserId(user.getId());
        refreshed.setUsername(user.getUsername());
        refreshed.setNickname(user.getNickname());
        refreshed.setStatus(user.getStatus());
        refreshed.setNeedChangePwd(loginUser.getNeedChangePwd());
        refreshed.setToken(loginUser.getToken());
        refreshed.setLoginTime(loginUser.getLoginTime());
        List<String> roles = menuMapper.selectRoleKeysByUserId(user.getId());
        refreshed.setRoles(roles == null ? Collections.emptyList() : roles);
        if (Constants.SUPER_ADMIN_ID.equals(user.getId()) || refreshed.getRoles().contains(Constants.ROLE_ADMIN)) {
            refreshed.setPermissions(new ArrayList<String>(Collections.singletonList(Constants.ALL_PERMISSION)));
        } else {
            List<String> perms = menuMapper.selectPermsByUserId(user.getId());
            refreshed.setPermissions(perms == null ? Collections.emptyList() : perms);
        }
        LocalDateTime expire = roleGrantMapper.selectEarliestTempExpire(user.getId());
        if (expire != null) {
            refreshed.setTempAuthExpireAt(expire.atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli());
        }
        return refreshed;
    }
}
