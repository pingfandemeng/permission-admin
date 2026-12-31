package com.example.permission.modules.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.permission.modules.workflow.entity.WfRoleGrant;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

@Mapper
public interface WfRoleGrantMapper extends BaseMapper<WfRoleGrant> {

    @Select("SELECT MIN(expire_time) FROM wf_role_grant WHERE user_id = #{userId} AND status = 1 AND grant_type = 2 "
            + "AND expire_time IS NOT NULL AND expire_time > NOW()")
    LocalDateTime selectEarliestTempExpire(@Param("userId") Long userId);
}
