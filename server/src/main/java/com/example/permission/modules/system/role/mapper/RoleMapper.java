package com.example.permission.modules.system.role.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.permission.modules.system.role.entity.SysRole;
import com.example.permission.modules.system.role.entity.SysUserRole;
import com.example.permission.modules.system.role.vo.UserRoleNameVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface RoleMapper extends BaseMapper<SysRole> {

    /** 查询用户绑定的角色ID */
    List<Long> selectRoleIdsByUserId(@Param("userId") Long userId);

    /** 查询用户绑定的角色（含名称），用于用户详情回显 */
    List<SysRole> selectRolesByUserId(@Param("userId") Long userId);

    /** 批量查询多个用户的角色名（避免列表页 N+1，返回 userId -> roleName 行） */
    List<UserRoleNameVO> selectRoleNamesByUserIds(@Param("userIds") List<Long> userIds);

    /** 批量插入用户-角色关联 */
    int insertUserRoles(@Param("userId") Long userId, @Param("roleIds") List<Long> roleIds);

    /** 删除用户的角色关联 */
    int deleteUserRoles(@Param("userId") Long userId);

    /** 批量删除多个用户的角色关联（用户删除用，一条 SQL） */
    int deleteUserRolesByUserIds(@Param("userIds") List<Long> userIds);

    /** 角色是否还分配给了用户（删除角色前校验） */
    int countUserByRoleId(@Param("roleId") Long roleId);

    /** 查询拥有某角色的用户ID（角色授权变更后踢下线用） */
    List<Long> selectUserIdsByRoleId(@Param("roleId") Long roleId);
}
