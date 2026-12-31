package com.example.permission.modules.workflow.dto;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.List;
import java.util.Map;

@Data
public class WfCollabDTO {
    @Size(max = 2000, message = "审批意见不能超过2000个字符")
    private String opinion;
    @Size(max = 500, message = "原因不能超过500个字符")
    private String reason;
    @Size(max = 64, message = "请求标识不能超过64个字符")
    private String requestId;
    @Min(value = 0, message = "表单版本号不能为负数")
    private Integer formRevision;
    private Map<String, Object> formPatch;
    private Long targetUserId;
    @Size(max = 64, message = "退回目标节点不能超过64个字符")
    private String targetNodeId;
    @Pattern(regexp = "before|after", message = "加签位置只能是 before 或 after")
    private String signType;
    private List<Long> userIds;
}
