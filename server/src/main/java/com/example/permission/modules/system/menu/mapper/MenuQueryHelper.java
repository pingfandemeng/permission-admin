package com.example.permission.modules.system.menu.mapper;

import com.example.permission.modules.system.menu.entity.SysMenu;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 菜单树工具：为给定菜单ID集合补齐所有祖先节点
 */
@Component
@RequiredArgsConstructor
public class MenuQueryHelper {

    private final MenuMapper menuMapper;

    /**
     * 返回「原集合 + 所有祖先ID」，去重并保序
     */
    public List<Long> withAncestors(List<Long> menuIds) {
        if (menuIds == null || menuIds.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> result = new LinkedHashSet<>(menuIds);
        List<Long> pending = new ArrayList<>(menuIds);
        while (!pending.isEmpty()) {
            List<SysMenu> parents = menuMapper.selectBatchIds(pending);
            List<Long> next = new ArrayList<>();
            for (SysMenu menu : parents) {
                Long pid = menu.getParentId();
                if (pid != null && pid != 0 && result.add(pid)) {
                    next.add(pid);
                }
            }
            pending = next;
        }
        return new ArrayList<>(result);
    }

    /**
     * 判断 candidateId 是否为 menuId 的子孙节点（防环）
     */
    public boolean isDescendant(Long menuId, Long candidateId) {
        if (menuId == null || candidateId == null) {
            return false;
        }
        Set<Long> visited = new HashSet<>();
        Long cur = candidateId;
        while (cur != null && cur != 0 && visited.add(cur)) {
            if (cur.equals(menuId)) {
                return true;
            }
            SysMenu menu = menuMapper.selectById(cur);
            if (menu == null) {
                break;
            }
            cur = menu.getParentId();
        }
        return false;
    }
}
