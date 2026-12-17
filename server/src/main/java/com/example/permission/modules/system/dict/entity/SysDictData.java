package com.example.permission.modules.system.dict.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.permission.common.core.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 字典数据表 sys_dict_data
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dict_data")
public class SysDictData extends BaseEntity {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 所属字典类型编码 */
    private String dictType;

    /** 显示标签 */
    private String dictLabel;

    /** 存储值 */
    private String dictValue;

    /** 排序（升序） */
    private Integer sort;

    /** 状态：0 正常，1 停用 */
    private Integer status;

    /** 备注 */
    private String remark;
}
