package com.example.permission.modules.system.role.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.TxAfterCommit;
import com.example.permission.modules.system.menu.entity.SysMenu;
import com.example.permission.modules.system.menu.mapper.MenuMapper;
import com.example.permission.modules.system.menu.mapper.MenuQueryHelper;
import com.example.permission.modules.system.role.dto.RoleAddDTO;
import com.example.permission.modules.system.role.dto.RoleMenuDTO;
import com.example.permission.modules.system.role.dto.RoleQuery;
import com.example.permission.modules.system.role.dto.RoleUpdateDTO;
import com.example.permission.modules.system.role.vo.RoleVO;
import com.example.permission.modules.system.role.entity.SysRole;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import com.example.permission.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 角色管理业务
 */
@Service
@RequiredArgsConstructor
public class RoleService {

    private final RoleMapper roleMapper;
    private final MenuMapper menuMapper;
    private final MenuQueryHelper menuQueryHelper;
    private final TokenService tokenService;

    public PageResult<RoleVO> page(RoleQuery query) {
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<>();
        if (query.getRoleName() != null && !query.getRoleName().trim().isEmpty()) {
            wrapper.like(SysRole::getRoleName, query.getRoleName().trim());
        }
        if (query.getRoleKey() != null && !query.getRoleKey().trim().isEmpty()) {
            wrapper.like(SysRole::getRoleKey, query.getRoleKey().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysRole::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(SysRole::getSort).orderByAsc(SysRole::getId);
        Page<SysRole> page = roleMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        List<RoleVO> rows = page.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(rows, page.getTotal());
    }

    /**
     * 启用角色下拉。非超管看不到超级管理员角色，避免把不可分配的角色暴露给普通账号。
     */
    public List<RoleVO> options() {
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SysRole::getStatus, Constants.STATUS_NORMAL)
                .orderByAsc(SysRole::getSort).orderByAsc(SysRole::getId);
        boolean superAdmin = isCurrentUserSuperAdmin();
        Set<String> ownPerms = currentPermissions();
        return roleMapper.selectList(wrapper).stream()
                .filter(role -> superAdmin || canGrantRole(role, ownPerms))
                .map(this::toVO)
                .collect(Collectors.toList());
    }

    public RoleVO detail(Long id) {
        return toVO(requireRole(id));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long add(RoleAddDTO dto) {
        checkStatus(dto.getStatus());
        String roleKey = dto.getRoleKey().trim();
        Long count = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleKey, roleKey));
        if (count != null && count > 0) {
            throw new ServiceException("角色标识已存在: " + roleKey);
        }
        SysRole role = new SysRole();
        role.setRoleName(dto.getRoleName().trim());
        role.setRoleKey(roleKey);
        role.setSort(dto.getSort() == null ? 0 : dto.getSort());
        role.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        role.setRemark(dto.getRemark() == null ? "" : dto.getRemark().trim());
        try {
            roleMapper.insert(role);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一索引 uk_role_key 冲突（前置查询与插入之间被并发插入）
            throw new ServiceException("角色标识已存在: " + roleKey);
        }
        return role.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, RoleUpdateDTO dto) {
        SysRole role = requireRole(id);
        checkStatus(dto.getStatus());
        String roleKey = dto.getRoleKey().trim();
        if (Constants.ROLE_ADMIN.equals(role.getRoleKey())) {
            if (!Constants.ROLE_ADMIN.equals(roleKey)) {
                throw new ServiceException("内置超级管理员角色的标识不允许修改");
            }
            if (dto.getStatus() != null && !Constants.STATUS_NORMAL.equals(dto.getStatus())) {
                throw new ServiceException("内置超级管理员角色不允许停用");
            }
        }
        if (!role.getRoleKey().equals(roleKey)) {
            Long count = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleKey, roleKey));
            if (count != null && count > 0) {
                throw new ServiceException("角色标识已存在: " + roleKey);
            }
        }
        role.setRoleName(dto.getRoleName().trim());
        role.setRoleKey(roleKey);
        if (dto.getSort() != null) {
            role.setSort(dto.getSort());
        }
        if (dto.getStatus() != null) {
            role.setStatus(dto.getStatus());
        }
        if (dto.getRemark() != null) {
            role.setRemark(dto.getRemark().trim());
        }
        try {
            roleMapper.updateById(role);
        } catch (DuplicateKeyException e) {
            // 并发兜底：唯一索引 uk_role_key 冲突
            throw new ServiceException("角色标识已存在: " + roleKey);
        }
        // 事务提交后再踢下线：回滚时不应把人踢掉
        TxAfterCommit.run(() -> kickUsersOfRole(id));
    }

    /**
     * 批量删除：内置角色、仍被用户绑定的角色禁止删除
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteByIds(List<Long> ids) {
        for (Long id : ids) {
            if (id == null) {
                continue;
            }
            SysRole role = requireRole(id);
            if (Constants.ROLE_ADMIN.equals(role.getRoleKey())) {
                throw new ServiceException("内置超级管理员角色不允许删除");
            }
            if (roleMapper.countUserByRoleId(id) > 0) {
                throw new ServiceException("角色「" + role.getRoleName() + "」已分配给用户，不允许删除");
            }
            menuMapper.deleteRoleMenus(id);
            roleMapper.deleteById(id);
        }
    }

    /**
     * 某角色已授权的菜单ID（含父节点，供树回显）
     */
    public List<Long> getRoleMenuIds(Long roleId) {
        requireRole(roleId);
        return menuMapper.selectMenuIdsByRoleId(roleId);
    }

    /**
     * 分配菜单权限：过滤无效ID，补齐祖先节点，覆盖写入；踢掉该角色下在线用户
     */
    @Transactional(rollbackFor = Exception.class)
    public void assignMenus(Long roleId, RoleMenuDTO dto) {
        SysRole role = requireRole(roleId);
        if (Constants.ROLE_ADMIN.equals(role.getRoleKey())) {
            throw new ServiceException("超级管理员默认拥有全部权限，无需分配");
        }
        List<Long> menuIds = dto.getMenuIds() == null ? new ArrayList<>() : dto.getMenuIds().stream()
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (!menuIds.isEmpty()) {
            List<SysMenu> existing = menuMapper.selectBatchIds(menuIds);
            if (!isCurrentUserSuperAdmin()) {
                // 非超管授权：只能授出自己已拥有的权限，防止自我提权
                Set<String> ownPerms = currentPermissions();
                boolean claimed = existing.stream().anyMatch(m -> m.getPerms() != null
                        && !m.getPerms().trim().isEmpty() && !ownPerms.contains(m.getPerms().trim()));
                if (claimed) {
                    throw new ServiceException("无权分配超出自身权限范围的菜单");
                }
            }
            menuIds = existing.stream().map(SysMenu::getId).collect(Collectors.toList());
            // 补齐祖先，保证前端树能正确回显
            menuIds = menuQueryHelper.withAncestors(menuIds);
        }
        menuMapper.deleteRoleMenus(roleId);
        if (!menuIds.isEmpty()) {
            menuMapper.insertRoleMenus(roleId, menuIds);
        }
        // 事务提交后再踢下线：回滚时不应把人踢掉
        TxAfterCommit.run(() -> kickUsersOfRole(roleId));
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

    private boolean canGrantRole(SysRole role, Set<String> ownPerms) {
        if (Constants.ROLE_ADMIN.equals(role.getRoleKey())) {
            return false;
        }
        if (ownPerms.contains(Constants.ALL_PERMISSION)) {
            return true;
        }
        List<String> rolePerms = menuMapper.selectPermsByRoleId(role.getId());
        if (rolePerms == null) {
            return true;
        }
        for (String perm : rolePerms) {
            if (perm != null && !perm.trim().isEmpty() && !ownPerms.contains(perm.trim())) {
                return false;
            }
        }
        return true;
    }

    private Set<String> currentPermissions() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || loginUser.getPermissions() == null) {
            return Collections.emptySet();
        }
        return new HashSet<>(loginUser.getPermissions());
    }

    /**
     * 角色变更后：踢掉拥有该角色的全部在线用户，强制重新登录拉取新权限
     */
    private void kickUsersOfRole(Long roleId) {
        List<Long> userIds = roleMapper.selectUserIdsByRoleId(roleId);
        if (userIds != null) {
            for (Long uid : userIds) {
                tokenService.kickOutUser(uid);
            }
        }
    }

    private void checkStatus(Integer status) {
        if (status != null && !Constants.STATUS_NORMAL.equals(status) && !Constants.STATUS_DISABLED.equals(status)) {
            throw new ServiceException("状态值非法");
        }
    }

    private SysRole requireRole(Long id) {
        SysRole role = roleMapper.selectById(id);
        if (role == null) {
            throw new ServiceException("角色不存在或已删除");
        }
        return role;
    }

    private RoleVO toVO(SysRole role) {
        RoleVO vo = new RoleVO();
        BeanUtils.copyProperties(role, vo);
        return vo;
    }
}
