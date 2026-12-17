package com.example.permission.modules.system.menu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.permission.common.core.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 菜单权限表 sys_menu：目录 M / 菜单 C / 按钮 F 统一存储
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_menu")
public class SysMenu extends BaseEntity {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 父菜单ID，0 表示根节点 */
    private Long parentId;

    /** 菜单名称 */
    private String menuName;

    /** 类型：M 目录，C 菜单，F 按钮 */
    private String menuType;

    /** 路由地址 */
    private String path;

    /** 前端组件路径 */
    private String component;

    /** 权限标识，如 system:user:add */
    private String perms;

    /** 图标名 */
    private String icon;

    /** 同级排序 */
    private Integer sort;

    /** 是否显示：0 显示，1 隐藏 */
    private Integer visible;

    /** 状态：0 正常，1 停用 */
    private Integer status;
}
