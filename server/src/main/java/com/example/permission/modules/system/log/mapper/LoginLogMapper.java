package com.example.permission.modules.system.log.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.permission.modules.system.log.entity.SysLoginLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface LoginLogMapper extends BaseMapper<SysLoginLog> {
}
