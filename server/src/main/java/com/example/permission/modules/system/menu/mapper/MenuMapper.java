package com.example.permission.modules.system.menu.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.permission.modules.system.menu.entity.SysMenu;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 菜单 Mapper（关联查询写在 XML：MenuMapper.xml）
 */
@Mapper
public interface MenuMapper extends BaseMapper<SysMenu> {

    /**
     * 查询某用户拥有的全部权限标识（去重）
     */
    List<String> selectPermsByUserId(@Param("userId") Long userId);

    /**
     * 查询某用户拥有的角色标识
     */
    List<String> selectRoleKeysByUserId(@Param("userId") Long userId);

    /**
     * 查询某用户可访问的菜单（M/C，状态正常，按 sort 排序）
     */
    List<SysMenu> selectMenusByUserId(@Param("userId") Long userId);

    /**
     * 查询某角色已授权的菜单ID（供前端树回显）
     */
    List<Long> selectMenuIdsByRoleId(@Param("roleId") Long roleId);

    /**
     * 查询某角色拥有的权限标识
     */
    List<String> selectPermsByRoleId(@Param("roleId") Long roleId);

    /**
     * 查询授权了某菜单的角色ID
     */
    List<Long> selectRoleIdsByMenuId(@Param("menuId") Long menuId);

    /**
     * 删除角色-菜单关联（授权前清理）
     */
    int deleteRoleMenus(@Param("roleId") Long roleId);

    /**
     * 批量插入角色-菜单关联
     */
    int insertRoleMenus(@Param("roleId") Long roleId, @Param("menuIds") List<Long> menuIds);

    /**
     * 菜单是否被角色引用
     */
    int countRoleMenuByMenuId(@Param("menuId") Long menuId);
}
