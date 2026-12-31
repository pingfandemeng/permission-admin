package com.example.permission.modules.system.menu.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.modules.system.menu.entity.SysMenu;
import com.example.permission.modules.system.menu.mapper.MenuMapper;
import com.example.permission.modules.system.menu.vo.MenuTreeVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 菜单树构建（登录后 /auth/me 用）
 */
@Service
@RequiredArgsConstructor
public class MenuService {

    private final MenuMapper menuMapper;

    /**
     * 当前用户的菜单树（仅 M/C，按 sort 升序）
     */
    public List<MenuTreeVO> getUserMenuTree(Long userId) {
        List<SysMenu> menus = menuMapper.selectMenusByUserId(userId);
        List<MenuTreeVO> nodes = menus.stream().map(MenuService::toTreeNode).collect(Collectors.toList());
        return buildTree(nodes);
    }

    /**
     * 全部菜单树（管理页用，支持 name/status 过滤；过滤时保留命中节点的祖先）
     */
    public List<MenuTreeVO> getAllMenuTree(String menuName, Integer status) {
        LambdaQueryWrapper<SysMenu> wrapper = new LambdaQueryWrapper<>();
        if (menuName != null && !menuName.trim().isEmpty()) {
            wrapper.like(SysMenu::getMenuName, menuName.trim());
        }
        if (status != null) {
            wrapper.eq(SysMenu::getStatus, status);
        }
        wrapper.orderByAsc(SysMenu::getParentId).orderByAsc(SysMenu::getSort).orderByAsc(SysMenu::getId);
        List<SysMenu> all = menuMapper.selectList(wrapper);
        if ((menuName != null && !menuName.trim().isEmpty()) || status != null) {
            return buildTreeWithAncestors(toNodes(all));
        }
        return buildTree(toNodes(all));
    }

    public static MenuTreeVO toTreeNode(SysMenu menu) {
        MenuTreeVO vo = new MenuTreeVO();
        vo.setId(menu.getId());
        vo.setParentId(menu.getParentId());
        vo.setMenuName(menu.getMenuName());
        vo.setMenuType(menu.getMenuType());
        vo.setPath(menu.getPath());
        vo.setComponent(menu.getComponent());
        vo.setPerms(menu.getPerms());
        vo.setIcon(menu.getIcon());
        vo.setSort(menu.getSort());
        vo.setVisible(menu.getVisible());
        vo.setStatus(menu.getStatus());
        return vo;
    }

    private List<MenuTreeVO> toNodes(List<SysMenu> menus) {
        return menus.stream().map(MenuService::toTreeNode).collect(Collectors.toList());
    }

    /**
     * 列表转树：parent_id=0 为根；节点按 sort、id 排序
     */
    public static List<MenuTreeVO> buildTree(List<MenuTreeVO> list) {
        Map<Long, MenuTreeVO> map = list.stream().collect(Collectors.toMap(MenuTreeVO::getId, n -> n,
                (a, b) -> a, LinkedHashMap::new));
        List<MenuTreeVO> roots = new ArrayList<>();
        for (MenuTreeVO node : list) {
            Long parentId = node.getParentId() == null ? 0L : node.getParentId();
            MenuTreeVO parent = map.get(parentId);
            if (parentId == 0 || parent == null || node.getId().equals(parentId)) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        Comparator<MenuTreeVO> comparator = Comparator
                .comparing((MenuTreeVO n) -> n.getSort() == null ? 0 : n.getSort())
                .thenComparing(MenuTreeVO::getId);
        sortRecursively(roots, comparator);
        return roots;
    }

    private static void sortRecursively(List<MenuTreeVO> nodes, Comparator<MenuTreeVO> comparator) {
        nodes.sort(comparator);
        for (MenuTreeVO node : nodes) {
            if (!node.getChildren().isEmpty()) {
                sortRecursively(node.getChildren(), comparator);
            }
        }
    }

    /**
     * 带祖先补齐的树：把命中的节点及其所有祖先都纳入树中
     */
    private List<MenuTreeVO> buildTreeWithAncestors(List<MenuTreeVO> all) {
        // 这里直接用全量数据构建树，避免过滤掉父节点导致树断裂
        LambdaQueryWrapper<SysMenu> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByAsc(SysMenu::getParentId).orderByAsc(SysMenu::getSort).orderByAsc(SysMenu::getId);
        List<SysMenu> allMenus = menuMapper.selectList(wrapper);
        List<MenuTreeVO> fullTree = buildTree(toNodes(allMenus));

        // 命中集合（含自身及所有祖先）
        Map<Long, Boolean> hit = new LinkedHashMap<>();
        Set<Long> matched = new HashSet<>();
        for (MenuTreeVO n : all) {
            matched.add(n.getId());
        }
        // 自底向上：标记所有祖先链
        Map<Long, MenuTreeVO> index = new LinkedHashMap<>();
        collectIndex(fullTree, index);
        for (Long id : matched) {
            MenuTreeVO cur = index.get(id);
            while (cur != null) {
                hit.put(cur.getId(), Boolean.TRUE);
                cur = cur.getParentId() == null ? null : index.get(cur.getParentId());
            }
        }
        return prune(fullTree, hit);
    }

    private void collectIndex(List<MenuTreeVO> nodes, Map<Long, MenuTreeVO> index) {
        for (MenuTreeVO n : nodes) {
            index.put(n.getId(), n);
            collectIndex(n.getChildren(), index);
        }
    }

    private List<MenuTreeVO> prune(List<MenuTreeVO> nodes, Map<Long, Boolean> hit) {
        List<MenuTreeVO> result = new ArrayList<>();
        for (MenuTreeVO n : nodes) {
            List<MenuTreeVO> children = prune(n.getChildren(), hit);
            if (hit.containsKey(n.getId()) || !children.isEmpty()) {
                n.setChildren(children);
                result.add(n);
            }
        }
        return result;
    }
}
