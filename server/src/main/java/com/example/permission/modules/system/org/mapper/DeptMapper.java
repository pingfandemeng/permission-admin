package com.example.permission.modules.system.org.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.permission.modules.system.org.entity.SysDept;
import com.example.permission.modules.system.user.entity.SysUser;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DeptMapper extends BaseMapper<SysDept> {

    @Select("SELECT dept_id FROM sys_user_dept WHERE user_id = #{userId} AND is_primary = 1 LIMIT 1")
    Long selectPrimaryDeptId(@Param("userId") Long userId);

    @Select("SELECT dept_id FROM sys_user_dept WHERE user_id = #{userId}")
    List<Long> selectDeptIdsByUserId(@Param("userId") Long userId);

    @Select("SELECT user_id FROM sys_dept_leader WHERE dept_id = #{deptId} ORDER BY sort, user_id")
    List<Long> selectLeaderIds(@Param("deptId") Long deptId);

    @Select("SELECT COUNT(1) FROM sys_user_dept WHERE dept_id = #{deptId}")
    int countMembers(@Param("deptId") Long deptId);

    @Select("SELECT COUNT(1) FROM sys_dept WHERE parent_id = #{deptId} AND deleted = 0")
    int countChildren(@Param("deptId") Long deptId);

    @Delete("DELETE FROM sys_user_dept WHERE user_id = #{userId}")
    int deleteUserDepts(@Param("userId") Long userId);

    @Delete("DELETE FROM sys_user_post WHERE user_id = #{userId}")
    int deleteUserPosts(@Param("userId") Long userId);

    @Delete("DELETE FROM sys_dept_leader WHERE dept_id = #{deptId}")
    int deleteLeaders(@Param("deptId") Long deptId);

    @Insert("INSERT INTO sys_user_dept (user_id, dept_id, is_primary) VALUES (#{userId}, #{deptId}, #{primary})")
    int insertUserDept(@Param("userId") Long userId, @Param("deptId") Long deptId, @Param("primary") int primary);

    @Insert("INSERT INTO sys_user_post (user_id, dept_id, post_id) VALUES (#{userId}, #{deptId}, #{postId})")
    int insertUserPost(@Param("userId") Long userId, @Param("deptId") Long deptId, @Param("postId") Long postId);

    @Insert("INSERT INTO sys_dept_leader (dept_id, user_id, sort) VALUES (#{deptId}, #{userId}, #{sort})")
    int insertLeader(@Param("deptId") Long deptId, @Param("userId") Long userId, @Param("sort") int sort);

    @Select("SELECT post_id FROM sys_user_post WHERE user_id = #{userId}")
    List<Long> selectPostIdsByUserId(@Param("userId") Long userId);

    @Select("SELECT DISTINCT u.* FROM sys_user u INNER JOIN sys_user_post up ON up.user_id = u.id "
            + "WHERE u.deleted = 0 AND u.status = 0 AND up.dept_id = #{deptId} AND up.post_id = #{postId}")
    List<SysUser> selectUsersByDeptPost(@Param("deptId") Long deptId, @Param("postId") Long postId);

    @Select("SELECT u.id, u.username, u.nickname, u.status FROM sys_user u "
            + "INNER JOIN sys_user_dept ud ON ud.user_id = u.id WHERE ud.dept_id = #{deptId} AND u.deleted = 0")
    List<SysUser> selectMembers(@Param("deptId") Long deptId);
}
