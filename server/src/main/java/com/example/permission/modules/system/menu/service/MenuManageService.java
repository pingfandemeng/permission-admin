package com.example.permission.modules.system.menu.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.menu.dto.MenuDTO;
import com.example.permission.modules.system.menu.entity.SysMenu;
import com.example.permission.modules.system.menu.mapper.MenuMapper;
import com.example.permission.modules.system.menu.mapper.MenuQueryHelper;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.common.util.TxAfterCommit;
import com.example.permission.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 菜单管理业务（增删改查 + 按类型校验）
 */
@Service
@RequiredArgsConstructor
public class MenuManageService {

    private final MenuMapper menuMapper;
    private final MenuQueryHelper menuQueryHelper;
    private final RoleMapper roleMapper;
    private final TokenService tokenService;

    public SysMenu detail(Long id) {
        SysMenu menu = menuMapper.selectById(id);
        if (menu == null) {
            throw new ServiceException("菜单不存在或已删除");
        }
        return menu;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long add(MenuDTO dto) {
        validate(dto, null);
        SysMenu menu = new SysMenu();
        apply(menu, dto);
        menuMapper.insert(menu);
        return menu.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, MenuDTO dto) {
        SysMenu menu = detail(id);
        validate(dto, id);
        if (dto.getParentId() != null && menuQueryHelper.isDescendant(id, dto.getParentId())) {
            throw new ServiceException("父级不能是自身或其子节点");
        }
        apply(menu, dto);
        menuMapper.updateById(menu);
        // 权限标识变化后，旧会话里仍是登录时的权限，提交后再踢掉受影响用户
        TxAfterCommit.run(() -> kickUsersByMenuId(id));
    }

    private void kickUsersByMenuId(Long menuId) {
        List<Long> roleIds = menuMapper.selectRoleIdsByMenuId(menuId);
        if (roleIds == null) {
            return;
        }
        for (Long roleId : roleIds) {
            List<Long> userIds = roleMapper.selectUserIdsByRoleId(roleId);
            if (userIds == null) {
                continue;
            }
            for (Long userId : userIds) {
                tokenService.kickOutUser(userId);
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        detail(id);
        Long children = menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getParentId, id));
        if (children != null && children > 0) {
            throw new ServiceException("存在子菜单，不允许删除");
        }
        if (menuMapper.countRoleMenuByMenuId(id) > 0) {
            throw new ServiceException("菜单已分配给角色，不允许删除");
        }
        menuMapper.deleteById(id);
    }

    /**
     * 按类型校验若干字段 + perms 全局唯一
     */
    private void validate(MenuDTO dto, Long excludeId) {
        String type = dto.getMenuType();
        if (Constants.MENU_TYPE_DIR.equals(type)) {
            if (isBlank(dto.getPath())) {
                throw new ServiceException("目录必须填写路由地址");
            }
        } else if (Constants.MENU_TYPE_MENU.equals(type)) {
            if (isBlank(dto.getPath()) || isBlank(dto.getComponent())) {
                throw new ServiceException("菜单必须填写路由地址和组件路径");
            }
        } else if (Constants.MENU_TYPE_BUTTON.equals(type)) {
            if (isBlank(dto.getPerms())) {
                throw new ServiceException("按钮必须填写权限标识");
            }
        }
        if (!isBlank(dto.getPerms())) {
            String perms = dto.getPerms().trim();
            if (!perms.matches("^[a-z][a-z0-9]*(:[a-z0-9_]+){2,}$")) {
                throw new ServiceException("权限标识格式应为 模块:资源:动作，如 system:user:add");
            }
            LambdaQueryWrapper<SysMenu> wrapper = new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getPerms, perms);
            if (excludeId != null) {
                wrapper.ne(SysMenu::getId, excludeId);
            }
            Long count = menuMapper.selectCount(wrapper);
            if (count != null && count > 0) {
                throw new ServiceException("权限标识已存在: " + perms);
            }
        }
        if (dto.getParentId() != null && dto.getParentId() != 0) {
            SysMenu parent = menuMapper.selectById(dto.getParentId());
            if (parent == null) {
                throw new ServiceException("父级菜单不存在");
            }
        }
        if (dto.getStatus() != null && !Constants.STATUS_NORMAL.equals(dto.getStatus())
                && !Constants.STATUS_DISABLED.equals(dto.getStatus())) {
            throw new ServiceException("状态值非法");
        }
    }

    private void apply(SysMenu menu, MenuDTO dto) {
        menu.setParentId(dto.getParentId() == null ? 0L : dto.getParentId());
        menu.setMenuName(dto.getMenuName().trim());
        menu.setMenuType(dto.getMenuType());
        menu.setPath(dto.getPath() == null ? null : dto.getPath().trim());
        menu.setComponent(dto.getComponent() == null ? null : dto.getComponent().trim());
        menu.setPerms(dto.getPerms() == null || dto.getPerms().trim().isEmpty() ? null : dto.getPerms().trim());
        menu.setIcon(dto.getIcon() == null ? null : dto.getIcon().trim());
        // 按钮类型没有显示/路由概念，统一给默认值
        menu.setSort(dto.getSort() == null ? 0 : dto.getSort());
        menu.setVisible(Constants.MENU_TYPE_BUTTON.equals(dto.getMenuType()) ? 0
                : (dto.getVisible() == null ? 0 : dto.getVisible()));
        menu.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
