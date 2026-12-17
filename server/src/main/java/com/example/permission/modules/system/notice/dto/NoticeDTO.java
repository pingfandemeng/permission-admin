package com.example.permission.modules.system.notice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 公告新增/修改请求
 */
@Data
@Schema(description = "通知公告")
public class NoticeDTO {

    @NotBlank(message = "公告标题不能为空")
    @Size(max = 100, message = "公告标题不能超过 100 个字符")
    private String title;

    @Size(max = 5000, message = "公告内容不能超过 5000 个字符")
    private String content;

    @Schema(description = "公告类型：1 通知，2 公告")
    private Integer noticeType;

    @Schema(description = "状态：0 正常（发布），1 关闭")
    private Integer status;
}
