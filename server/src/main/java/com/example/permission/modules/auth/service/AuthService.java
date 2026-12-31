package com.example.permission.modules.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.CacheKeys;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.auth.dto.LoginBody;
import com.example.permission.modules.auth.vo.LoginVO;
import com.example.permission.modules.auth.vo.MeVO;
import com.example.permission.modules.system.config.service.ConfigService;
import com.example.permission.modules.system.menu.mapper.MenuMapper;
import com.example.permission.modules.system.menu.service.MenuService;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.system.user.vo.UserVO;
import com.example.permission.modules.workflow.mapper.WfRoleGrantMapper;
import com.example.permission.security.ClientInfoHelper;
import com.example.permission.security.JwtTokenProvider;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import com.example.permission.security.TokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 登录认证业务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final MenuMapper menuMapper;
    private final MenuService menuService;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenService tokenService;
    private final CaptchaService captchaService;
    private final ClientInfoHelper clientInfoHelper;
    private final StringRedisTemplate stringRedisTemplate;
    private final RateLimitService rateLimitService;
    private final ConfigService configService;
    private final WfRoleGrantMapper roleGrantMapper;

    /** 失败计数原子自增并保证有 TTL（ARGC[1]=过期秒数），避免中途异常留下永不过期的锁 */
    private static final DefaultRedisScript<Long> INCR_WITH_TTL = new DefaultRedisScript<>(
            "local c = redis.call('incr', KEYS[1])\n"
                    + "local t = redis.call('ttl', KEYS[1])\n"
                    + "if c == 1 or t < 0 then redis.call('expire', KEYS[1], tonumber(ARGV[1])) end\n"
                    + "return c", Long.class);

    @Value("${login.max-fail-count:5}")
    private int maxFailCount;

    @Value("${login.lock-minutes:10}")
    private int lockMinutes;

    /** 生效的失败锁定次数（优先读系统参数，缺省回退配置文件） */
    private int maxFailCount() {
        int v = configService.getInt(Constants.CFG_LOGIN_MAX_FAIL, maxFailCount);
        return v <= 0 ? maxFailCount : v;
    }

    private int lockMinutes() {
        int v = configService.getInt(Constants.CFG_LOGIN_LOCK_MINUTES, lockMinutes);
        return v <= 0 ? lockMinutes : v;
    }

    /**
     * 登录：验证码 → 防暴力破解 → 账号密码 → 组装权限 → 签发 token + 写 Redis 会话
     */
    public LoginVO login(LoginBody body, HttpServletRequest request) {
        String username = body.getUsername().trim();
        String ip = ClientInfoHelper.getClientIp(request);
        String ua = request.getHeader("User-Agent");

        // 0. 登录接口按 IP 限流（防刷）
        rateLimitService.checkLogin(ip);

        // 1. 验证码（一次性，校验后即删）
        captchaService.validate(body.getUuid(), body.getCode());

        // 2. 登录失败次数限制，防止暴力破解
        // 失败计数键统一用小写用户名：数据库用户名排序规则大小写不敏感，避免改大小写绕过锁定
        String failKey = CacheKeys.LOGIN_FAIL + username.toLowerCase(Locale.ROOT);
        String failStr = stringRedisTemplate.opsForValue().get(failKey);
        long failCount = 0;
        try {
            if (failStr != null) {
                failCount = Long.parseLong(failStr);
            }
        } catch (NumberFormatException ignored) {
            // 计数异常按 0 处理，登录成功后会被清理
        }
        if (failCount >= maxFailCount()) {
            long ttl = stringRedisTemplate.getExpire(failKey);
            String tip = "账号已被临时锁定，请 " + Math.max(ttl, 1) + " 秒后重试";
            clientInfoHelper.saveLoginLog(username, ip, ua, 1, tip);
            throw new ServiceException(1002, tip);
        }

        // 3. 查用户（deleted=0 由 @TableLogic 自动带上）
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username)
                .last("LIMIT 1"));
        if (user == null || !passwordEncoder.matches(body.getPassword(), user.getPassword())) {
            recordFail(failKey);
            clientInfoHelper.saveLoginLog(username, ip, ua, 1, "用户名或密码错误");
            throw new ServiceException(1001, "用户名或密码错误");
        }
        if (!Constants.STATUS_NORMAL.equals(user.getStatus())) {
            clientInfoHelper.saveLoginLog(username, ip, ua, 1, "账号已停用");
            throw new ServiceException(1002, "账号已停用，请联系管理员");
        }
        // 登录成功清空失败计数
        stringRedisTemplate.delete(failKey);

        // 4. 组装登录用户（角色 + 权限集合）
        LoginUser loginUser = buildLoginUser(user);

        // 4.5 单端登录策略：开启时先踢掉该用户的全部旧会话，再签发新会话
        if (configService.isSingleSession()) {
            tokenService.kickOutUser(user.getId());
        }

        // 5. 签发 JWT + 写 Redis 会话
        JwtTokenProvider.TokenInfo tokenInfo = jwtTokenProvider.createToken(user.getId());
        loginUser.setLoginTime(System.currentTimeMillis() / 1000);
        tokenService.saveSession(tokenInfo.getJti(), user.getId(), loginUser, tokenInfo.getExpiresIn());

        // 6. 登录日志
        clientInfoHelper.saveLoginLog(username, ip, ua, 0, "登录成功");

        // 7. 是否需要强制修改初始密码（admin 豁免）
        boolean needChangePwd = needChangePwd(user);
        LoginVO vo = new LoginVO(tokenInfo.getToken(), tokenInfo.getExpiresIn());
        vo.setNeedChangePwd(needChangePwd);
        if (needChangePwd) {
            vo.setTip("首次登录请先修改初始密码");
        }
        return vo;
    }

    private void recordFail(String failKey) {
        // 一次 Lua 完成 INCR + EXPIRE，避免两次调用之间失败导致计数键永不过期
        stringRedisTemplate.execute(INCR_WITH_TTL, Collections.singletonList(failKey),
                String.valueOf(lockMinutes() * 60L));
    }

    /**
     * 是否需要强制修改初始密码：管理员重置密码/新建用户时标记的 needChangePwd=1，
     * 超级管理员（admin）与内置超管账号豁免。
     */
    public boolean needChangePwd(SysUser user) {
        if (user == null) {
            return false;
        }
        if (Constants.SUPER_ADMIN_ID.equals(user.getId()) || "admin".equalsIgnoreCase(user.getUsername())) {
            return false;
        }
        return Integer.valueOf(1).equals(user.getNeedChangePwd());
    }

    /**
     * 构造 LoginUser：超管直接授予 *:*:*，否则取菜单表中该用户全部权限标识
     */
    public LoginUser buildLoginUser(SysUser user) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setNickname(user.getNickname());
        loginUser.setStatus(user.getStatus());
        loginUser.setNeedChangePwd(needChangePwd(user));

        List<String> roles = menuMapper.selectRoleKeysByUserId(user.getId());
        if (roles == null) {
            roles = Collections.emptyList();
        }
        loginUser.setRoles(roles);

        if (Constants.SUPER_ADMIN_ID.equals(user.getId()) || roles.contains(Constants.ROLE_ADMIN)) {
            loginUser.setPermissions(new ArrayList<>(Collections.singletonList(Constants.ALL_PERMISSION)));
        } else {
            List<String> perms = menuMapper.selectPermsByUserId(user.getId());
            loginUser.setPermissions(perms == null ? Collections.emptyList() : perms);
        }
        LocalDateTime expire = roleGrantMapper.selectEarliestTempExpire(user.getId());
        if (expire != null) {
            loginUser.setTempAuthExpireAt(expire.atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli());
        }
        return loginUser;
    }

    /**
     * 登出：删除会话，JWT 即使未过期也无法再用
     */
    public void logout() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || loginUser.getToken() == null) {
            return;
        }
        io.jsonwebtoken.Claims claims = jwtTokenProvider.parse(loginUser.getToken());
        if (claims != null) {
            tokenService.removeSession(claims.getId(), loginUser.getUserId());
        }
    }

    /**
     * 当前登录人信息：用户资料 + 角色 + 权限 + 菜单树
     */
    public MeVO me() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            throw new ServiceException(401, "未登录或登录已过期");
        }
        SysUser user = userMapper.selectById(loginUser.getUserId());
        if (user == null) {
            throw new ServiceException(401, "用户不存在或已删除");
        }
        MeVO vo = new MeVO();
        UserVO userVO = new UserVO();
        BeanUtils.copyProperties(user, userVO);
        vo.setUser(userVO);
        vo.setRoles(loginUser.getRoles());
        vo.setPermissions(loginUser.getPermissions());
        vo.setMenus(menuService.getUserMenuTree(loginUser.getUserId()));
        vo.setNeedChangePwd(needChangePwd(user));
        return vo;
    }
}
