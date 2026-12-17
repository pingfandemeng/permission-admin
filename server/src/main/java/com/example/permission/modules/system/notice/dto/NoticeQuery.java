package com.example.permission.modules.system.notice.dto;

import com.example.permission.common.core.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeQuery extends PageQuery {

    /** 标题（模糊） */
    private String title;

    /** 类型 */
    private Integer noticeType;

    private Integer status;
}
