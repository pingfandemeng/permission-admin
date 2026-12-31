package com.example.permission.modules.system.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.CacheKeys;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.TxAfterCommit;
import com.example.permission.modules.system.role.entity.SysRole;
import com.example.permission.modules.system.role.vo.UserRoleNameVO;
import com.example.permission.modules.system.menu.mapper.MenuMapper;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.system.user.dto.AssignRoleDTO;
import com.example.permission.modules.system.user.dto.ResetPasswordDTO;
import com.example.permission.modules.system.user.dto.UserAddDTO;
import com.example.permission.modules.system.user.dto.UserQuery;
import com.example.permission.modules.system.user.dto.UserUpdateDTO;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.system.user.vo.UserVO;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityService;
import com.example.permission.security.SecurityUtils;
import com.example.permission.security.TokenService;
import com.example.permission.modules.system.config.service.ConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户管理业务
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final MenuMapper menuMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final SecurityService securityService;
    private final PasswordPolicyService passwordPolicyService;
    private final StringRedisTemplate stringRedisTemplate;
    private final ConfigService configService;

    /**
     * 分页查询（不返回密码）
     */
    public PageResult<UserVO> page(UserQuery query) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (query.getUsername() != null && !query.getUsername().trim().isEmpty()) {
            wrapper.like(SysUser::getUsername, query.getUsername().trim());
        }
        if (query.getNickname() != null && !query.getNickname().trim().isEmpty()) {
            wrapper.like(SysUser::getNickname, query.getNickname().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysUser::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(SysUser::getId);
        Page<SysUser> page = userMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        List<UserVO> rows = page.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        // 填充登录失败锁定状态（Redis login:fail:{username}），整页一次性 pipeline 取
        fillLockState(rows, configService.getLoginMaxFailCount());
        fillRoleNames(rows);
        return PageResult.of(rows, page.getTotal());
    }

    /**
     * 详情（含已绑定角色）
     */
    public UserVO detail(Long id) {
        SysUser user = requireUser(id);
        UserVO vo = toVO(user);
        List<SysRole> roles = roleMapper.selectRolesByUserId(id);
        vo.setRoleIds(roles.stream().map(SysRole::getId).collect(Collectors.toList()));
        vo.setRoleNames(roles.stream().map(SysRole::getRoleName).collect(Collectors.toList()));
        return vo;
    }

    /**
     * 新增用户：用户名唯一、密码 BCrypt 加密、角色校验，同一事务
     */
    @Transactional(rollbackFor = Exception.class)
    public Long add(UserAddDTO dto) {
        String username = dto.getUsername().trim();
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (exists != null && exists > 0) {
            throw new ServiceException("用户名已存在: " + username);
        }
        if (dto.getStatus() != null && !Constants.STATUS_NORMAL.equals(dto.getStatus())
                && !Constants.STATUS_DISABLED.equals(dto.getStatus())) {
            throw new ServiceException("状态值非法");
        }
        // 统一密码策略校验
        passwordPolicyService.validate(dto.getPassword(), username);
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setPwdUpdateTime(LocalDateTime.now());
        // 新建用户默认首次登录需改密（与 admin 无关，新建的都是普通账号）
        user.setNeedChangePwd(1);
        user.setNickname(dto.getNickname().trim());
        user.setEmail(dto.getEmail() == null ? "" : dto.getEmail().trim());
        user.setPhone(dto.getPhone() == null ? "" : dto.getPhone().trim());
        user.setAvatar("");
        user.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        user.setRemark(dto.getRemark() == null ? "" : dto.getRemark().trim());
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一索引 uk_username 冲突（前置查询与插入之间被并发插入）
            throw new ServiceException("用户名已存在: " + username);
        }

        saveRoles(user.getId(), dto.getRoleIds());
        return user.getId();
    }

    /**
     * 修改基础信息；传了 roleIds 则同步更新角色（会踢下线）
     */
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, UserUpdateDTO dto) {
        SysUser user = requireUser(id);
        rejectIfCannotManageSuperAdmin(user);
        user.setNickname(dto.getNickname().trim());
        if (dto.getEmail() != null) {
            user.setEmail(dto.getEmail().trim());
        }
        if (dto.getPhone() != null) {
            user.setPhone(dto.getPhone().trim());
        }
        if (dto.getRemark() != null) {
            user.setRemark(dto.getRemark().trim());
        }
        userMapper.updateById(user);

        if (dto.getRoleIds() != null) {
            // 修改角色需要独立的 assignRole 权限，避免仅有 edit 权限的用户借编辑接口提权
            if (!securityService.hasPermi("system:user:assignRole")) {
                throw new ServiceException(403, "无权限分配角色");
            }
            if (!Constants.SUPER_ADMIN_ID.equals(id)) {
                List<Long> newRoleIds = dto.getRoleIds().stream()
                        .filter(Objects::nonNull).distinct().collect(Collectors.toList());
                Set<Long> currentRoleIds = new HashSet<>(roleMapper.selectRoleIdsByUserId(id));
                if (!currentRoleIds.equals(new HashSet<>(newRoleIds))) {
                    saveRoles(id, dto.getRoleIds());
                    // 事务提交后再踢下线：回滚时不应把人踢掉
                    TxAfterCommit.run(() -> tokenService.kickOutUser(id));
                }
            }
        }
    }

    /**
     * 批量删除：禁止删除自己、禁止删除超管；批量校验 + 批量删除关联/用户，事务提交后统一踢下线
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        List<Long> validIds = ids.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (validIds.isEmpty()) {
            return;
        }
        Long currentUserId = SecurityUtils.getUserId();
        if (validIds.contains(currentUserId)) {
            throw new ServiceException("不允许删除当前登录用户");
        }
        if (validIds.contains(Constants.SUPER_ADMIN_ID)) {
            throw new ServiceException("不允许删除内置超级管理员");
        }
        List<SysUser> users = userMapper.selectBatchIds(validIds);
        if (users.size() != validIds.size()) {
            // 保持原来的提示语义：不存在的 ID 与已删除一样，都按“用户不存在或已删除”提示
            throw new ServiceException("用户不存在或已删除");
        }
        roleMapper.deleteUserRolesByUserIds(validIds);
        userMapper.deleteBatchIds(validIds);
        TxAfterCommit.run(() -> validIds.forEach(tokenService::kickOutUser));
    }

    /**
     * 启用/停用：停用自己/超管拒绝；停用后踢下线
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status) {
        if (!Constants.STATUS_NORMAL.equals(status) && !Constants.STATUS_DISABLED.equals(status)) {
            throw new ServiceException("状态值非法");
        }
        requireUser(id);
        if (Constants.STATUS_DISABLED.equals(status)) {
            if (id.equals(SecurityUtils.getUserId())) {
                throw new ServiceException("不允许停用当前登录用户");
            }
            if (Constants.SUPER_ADMIN_ID.equals(id)) {
                throw new ServiceException("不允许停用内置超级管理员");
            }
        }
        SysUser user = new SysUser();
        user.setId(id);
        user.setStatus(status);
        userMapper.updateById(user);
        if (Constants.STATUS_DISABLED.equals(status)) {
            // 事务提交后再踢下线：回滚时不应把人踢掉
            TxAfterCommit.run(() -> tokenService.kickOutUser(id));
        }
    }

    /**
     * 管理员重置密码
     */
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long id, ResetPasswordDTO dto) {
        SysUser exist = requireUser(id);
        // 非超管不能重置内置超管或其他超级管理员账号的密码，避免借 resetPwd 接管超管
        if (isSuperAdminAccount(exist) || hasAdminRole(id)) {
            if (!isCurrentUserSuperAdmin()) {
                throw new ServiceException(403, "无权重置超级管理员密码");
            }
        }
        passwordPolicyService.validate(dto.getPassword(), exist.getUsername());
        SysUser user = new SysUser();
        user.setId(id);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setPwdUpdateTime(LocalDateTime.now());
        // 管理员重置密码后，除内置 admin 外都要求下次登录强制改密
        if (!isSuperAdminAccount(exist)) {
            user.setNeedChangePwd(1);
        }
        userMapper.updateById(user);
        // Redis 副作用统一放到事务提交后：回滚时不应误清锁定计数/误踢下线
        TxAfterCommit.run(() -> {
            // 重置密码同时解除登录失败锁定
            stringRedisTemplate.delete(CacheKeys.LOGIN_FAIL + exist.getUsername().toLowerCase(Locale.ROOT));
            tokenService.kickOutUser(id);
        });
    }

    /**
     * 解锁账号：清除登录失败计数
     */
    @Transactional(rollbackFor = Exception.class)
    public void unlock(Long id) {
        SysUser user = requireUser(id);
        stringRedisTemplate.delete(CacheKeys.LOGIN_FAIL + user.getUsername().toLowerCase(Locale.ROOT));
    }

    /**
     * 账号是否处于登录失败锁定中，返回剩余秒数；未锁定/未达阈值返回 null
     */
    /**
     * 批量填充账号锁定状态：一次 pipeline 取整页用户的失败计数与 TTL（原来每行 1~2 次 Redis 往返，50 行 = 50+ 次）
     */
    private void fillLockState(List<UserVO> rows, int maxFail) {
        if (rows.isEmpty()) {
            return;
        }
        try {
            List<Object> pipe = stringRedisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                for (UserVO vo : rows) {
                    byte[] key = (CacheKeys.LOGIN_FAIL + vo.getUsername().toLowerCase(Locale.ROOT))
                            .getBytes(StandardCharsets.UTF_8);
                    connection.get(key);
                    connection.ttl(key);
                }
                return null;
            });
            if (pipe == null || pipe.size() < rows.size() * 2) {
                return;
            }
            for (int i = 0; i < rows.size(); i++) {
                UserVO vo = rows.get(i);
                Object countObj = pipe.get(i * 2);
                Object ttlObj = pipe.get(i * 2 + 1);
                long count = 0L;
                if (countObj != null) {
                    try {
                        count = Long.parseLong(countObj.toString());
                    } catch (NumberFormatException ignore) {
                        // 计数异常按未锁定处理
                    }
                }
                long ttl = ttlObj instanceof Long ? (Long) ttlObj : -2L;
                boolean locked = count >= maxFail && ttl > 0;
                vo.setLocked(locked);
                vo.setLockRemainSeconds(locked ? ttl : 0L);
            }
        } catch (Exception e) {
            // Redis 不可用时列表照常返回，仅不显示锁定状态
        }
    }

    /** 内置超管账号（id=1 或用户名为 admin） */
    private boolean isSuperAdminAccount(SysUser user) {
        return Constants.SUPER_ADMIN_ID.equals(user.getId()) || "admin".equalsIgnoreCase(user.getUsername());
    }

    /**
     * 分配角色
     */
    @Transactional(rollbackFor = Exception.class)
    public void assignRoles(Long id, AssignRoleDTO dto) {
        requireUser(id);
        if (Constants.SUPER_ADMIN_ID.equals(id)) {
            throw new ServiceException("内置超级管理员的角色不允许修改");
        }
        saveRoles(id, dto.getRoleIds());
        // 事务提交后再踢下线：回滚时不应把人踢掉
        TxAfterCommit.run(() -> tokenService.kickOutUser(id));
    }

    /**
     * 校验角色ID存在、未删除、启用，再覆盖写入关联
     */
    private void saveRoles(Long userId, List<Long> roleIds) {
        List<Long> distinct = new ArrayList<>();
        if (!CollectionUtils.isEmpty(roleIds)) {
            distinct = roleIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        }
        if (!distinct.isEmpty()) {
            List<SysRole> roles = roleMapper.selectBatchIds(distinct);
            if (roles.size() != distinct.size()) {
                throw new ServiceException("存在无效的角色ID");
            }
            boolean hasDisabled = roles.stream().anyMatch(r -> !Constants.STATUS_NORMAL.equals(r.getStatus()));
            if (hasDisabled) {
                throw new ServiceException("不能分配已停用的角色");
            }
            // 防止普通管理员通过分配角色把自己的权限提升为超级管理员
            boolean hasSuperAdminRole = roles.stream()
                    .anyMatch(r -> Constants.ROLE_ADMIN.equals(r.getRoleKey()));
            if (hasSuperAdminRole && !isCurrentUserSuperAdmin()) {
                throw new ServiceException("无权分配超级管理员角色");
            }
            // 非超管只能授出自己已拥有的权限，避免借新增或分配角色制造更高权限账号
            if (!isCurrentUserSuperAdmin()) {
                rejectRolesBeyondOwnPermissions(roles);
            }
        }
        roleMapper.deleteUserRoles(userId);
        if (!distinct.isEmpty()) {
            roleMapper.insertUserRoles(userId, distinct);
        }
    }

    private boolean isCurrentUserSuperAdmin() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            return false;
        }
        if (Constants.SUPER_ADMIN_ID.equals(loginUser.getUserId())) {
            return true;
        }
        return loginUser.getRoles() != null && loginUser.getRoles().contains(Constants.ROLE_ADMIN);
    }

    private void rejectIfCannotManageSuperAdmin(SysUser user) {
        if ((isSuperAdminAccount(user) || hasAdminRole(user.getId())) && !isCurrentUserSuperAdmin()) {
            throw new ServiceException(403, "无权修改超级管理员");
        }
    }

    private void rejectRolesBeyondOwnPermissions(List<SysRole> roles) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        Set<String> ownPerms = loginUser == null || loginUser.getPermissions() == null
                ? Collections.emptySet()
                : new HashSet<>(loginUser.getPermissions());
        if (ownPerms.contains(Constants.ALL_PERMISSION)) {
            return;
        }
        for (SysRole role : roles) {
            List<String> rolePerms = menuMapper.selectPermsByRoleId(role.getId());
            if (rolePerms == null) {
                continue;
            }
            for (String perm : rolePerms) {
                if (perm != null && !perm.trim().isEmpty() && !ownPerms.contains(perm.trim())) {
                    throw new ServiceException(403, "无权分配超出自身权限范围的角色");
                }
            }
        }
    }

    private boolean hasAdminRole(Long userId) {
        List<SysRole> roles = roleMapper.selectRolesByUserId(userId);
        if (roles == null) {
            return false;
        }
        return roles.stream().anyMatch(r -> Constants.ROLE_ADMIN.equals(r.getRoleKey()));
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new ServiceException("用户不存在或已删除");
        }
        return user;
    }

    private UserVO toVO(SysUser user) {
        UserVO vo = new UserVO();
        BeanUtils.copyProperties(user, vo);
        vo.setRoleNames(Collections.emptyList());
        return vo;
    }

    /**
     * 列表页批量填充角色名称：一条 SQL 查完整页用户的角色，替代逐行查询的 N+1
     */
    private List<UserVO> fillRoleNames(List<UserVO> rows) {
        if (rows == null || rows.isEmpty()) {
            return rows;
        }
        List<Long> userIds = rows.stream().map(UserVO::getId).distinct().collect(Collectors.toList());
        Map<Long, List<String>> map = new HashMap<>();
        for (UserRoleNameVO item : roleMapper.selectRoleNamesByUserIds(userIds)) {
            map.computeIfAbsent(item.getUserId(), k -> new ArrayList<>()).add(item.getRoleName());
        }
        rows.forEach(r -> r.setRoleNames(map.getOrDefault(r.getId(), Collections.emptyList())));
        return rows;
    }
}
