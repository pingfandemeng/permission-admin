package com.example.permission.modules.workflow.mapper;

import com.example.permission.modules.system.user.entity.SysUser;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface WfSupportMapper {

    @Select("SELECT COUNT(1) FROM sys_user_role WHERE user_id = #{userId} AND role_id = #{roleId}")
    int countUserRole(@Param("userId") Long userId, @Param("roleId") Long roleId);

    @Select("SELECT create_time FROM sys_user_role WHERE user_id = #{userId} AND role_id = #{roleId}")
    LocalDateTime selectUserRoleCreateTime(@Param("userId") Long userId, @Param("roleId") Long roleId);

    @Insert("INSERT IGNORE INTO sys_user_role (user_id, role_id) VALUES (#{userId}, #{roleId})")
    int insertUserRole(@Param("userId") Long userId, @Param("roleId") Long roleId);

    @Delete("DELETE FROM sys_user_role WHERE user_id = #{userId} AND role_id = #{roleId}")
    int deleteUserRole(@Param("userId") Long userId, @Param("roleId") Long roleId);

    @Select("<script>"
            + "SELECT DISTINCT u.* FROM sys_user u "
            + "INNER JOIN ("
            + "  SELECT user_id, role_id FROM sys_user_role "
            + "  UNION "
            + "  SELECT user_id, role_id FROM wf_role_grant "
            + "  WHERE status = 1 AND grant_type = 2 AND start_time &lt;= NOW() AND expire_time IS NOT NULL AND expire_time &gt; NOW() "
            + ") ur ON ur.user_id = u.id "
            + "WHERE u.deleted = 0 AND u.status = 0 AND ur.role_id IN "
            + "<foreach collection='roleIds' item='roleId' open='(' separator=',' close=')'>#{roleId}</foreach>"
            + "</script>")
    List<SysUser> selectEnabledUsersByRoleIds(@Param("roleIds") List<Long> roleIds);

    @Select("SELECT perms FROM sys_menu m INNER JOIN sys_role_menu rm ON rm.menu_id = m.id "
            + "WHERE rm.role_id = #{roleId} AND m.deleted = 0 AND m.perms IS NOT NULL AND m.perms <> ''")
    List<String> selectPermsByRoleId(@Param("roleId") Long roleId);
}
