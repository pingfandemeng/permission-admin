package com.example.permission.modules.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.permission.modules.workflow.entity.WfInstance;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface WfInstanceMapper extends BaseMapper<WfInstance> {

    @Select("SELECT * FROM wf_instance WHERE id = #{id} FOR UPDATE")
    WfInstance selectForUpdate(@Param("id") Long id);
}
