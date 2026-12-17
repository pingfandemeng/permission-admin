package com.example.permission.modules.auth.vo;

import com.example.permission.modules.system.menu.vo.MenuTreeVO;
import com.example.permission.modules.system.user.vo.UserVO;
import lombok.Data;

import java.util.List;

/**
 * 当前登录人信息：前端用 permissions 控制按钮，用 menus 生成动态路由
 */
@Data
public class MeVO {

    private UserVO user;

    private List<String> roles;

    private List<String> permissions;

    /** 菜单树（仅 M/C，status=0） */
    private List<MenuTreeVO> menus;

    /** 是否需要强制修改初始密码（admin 恒为 false） */
    private Boolean needChangePwd = false;
}
