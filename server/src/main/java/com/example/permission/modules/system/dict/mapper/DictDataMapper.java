package com.example.permission.modules.system.dict.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.permission.modules.system.dict.entity.SysDictData;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface DictDataMapper extends BaseMapper<SysDictData> {

    /**
     * 单独改写字典值（不经过实体更新），用于软删撞唯一索引 uk_dict_data 时，
     * 先给已删记录换上不被占用的值再逻辑删除。
     */
    @Update("UPDATE sys_dict_data SET dict_value = #{dictValue} WHERE id = #{id}")
    int updateValueById(@Param("id") Long id, @Param("dictValue") String dictValue);
}
