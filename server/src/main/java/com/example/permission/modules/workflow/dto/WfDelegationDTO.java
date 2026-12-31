package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;

@Data
public class WfDelegationDTO {
    @NotNull(message = "受托人不能为空")
    private Long toUserId;
    private String processKey;
    @NotNull(message = "开始时间不能为空")
    private String startTime;
    @NotNull(message = "结束时间不能为空")
    private String endTime;
    private String remark;
}
