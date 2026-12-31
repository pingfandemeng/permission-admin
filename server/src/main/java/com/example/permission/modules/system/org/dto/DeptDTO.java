package com.example.permission.modules.system.org.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;

@Data
public class DeptDTO {
    private Long parentId;
    @NotBlank(message = "部门名称不能为空")
    @Size(max = 64)
    private String deptName;
    @NotBlank(message = "部门编码不能为空")
    @Size(max = 64)
    private String deptCode;
    private Integer sort;
    private Integer status;
    private String remark;
    private List<Long> leaderIds;
}
