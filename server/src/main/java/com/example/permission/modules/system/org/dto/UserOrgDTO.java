package com.example.permission.modules.system.org.dto;

import lombok.Data;

import java.util.List;

@Data
public class UserOrgDTO {
    private Long deptId;
    private List<Long> extraDeptIds;
    private List<Long> postIds;
}
