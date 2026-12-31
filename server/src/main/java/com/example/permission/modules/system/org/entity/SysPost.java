package com.example.permission.modules.system.org.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.permission.common.core.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_post")
public class SysPost extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String postName;
    private String postCode;
    private Integer sort;
    private Integer status;
    private String remark;
}
