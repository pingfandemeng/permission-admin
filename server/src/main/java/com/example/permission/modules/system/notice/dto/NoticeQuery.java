package com.example.permission.modules.system.notice.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.Size;

@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeQuery extends PageQuery {

    /** 标题（模糊） */
    @Size(max = 100, message = "标题不能超过 100 个字符")
    private String title;

    /** 类型 */
    private Integer noticeType;

    private Integer status;
}
