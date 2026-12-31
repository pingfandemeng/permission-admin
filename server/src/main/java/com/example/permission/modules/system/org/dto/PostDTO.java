package com.example.permission.modules.system.org.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Data
public class PostDTO {
    @NotBlank(message = "岗位名称不能为空")
    @Size(max = 64)
    private String postName;
    @NotBlank(message = "岗位编码不能为空")
    @Size(max = 64)
    private String postCode;
    private Integer sort;
    private Integer status;
    private String remark;
}
