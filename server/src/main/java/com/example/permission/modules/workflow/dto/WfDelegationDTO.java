package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class WfDelegationDTO {
    @NotNull(message = "受托人不能为空")
    private Long toUserId;
    @Size(max = 64, message = "流程标识不能超过64个字符")
    private String processKey;
    @NotBlank(message = "开始时间不能为空")
    private String startTime;
    @NotBlank(message = "结束时间不能为空")
    private String endTime;
    @Size(max = 255, message = "备注不能超过255个字符")
    private String remark;
}
