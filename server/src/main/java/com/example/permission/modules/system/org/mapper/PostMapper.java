package com.example.permission.modules.system.org.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.permission.modules.system.org.entity.SysPost;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PostMapper extends BaseMapper<SysPost> {

    @Select("SELECT COUNT(1) FROM sys_user_post WHERE post_id = #{postId}")
    int countUsers(@Param("postId") Long postId);
}
