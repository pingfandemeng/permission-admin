package com.example.permission.modules.system.org.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class UserOrgVO {
    private Long userId;
    private Long deptId;
    private String deptName;
    private List<Long> extraDeptIds = new ArrayList<Long>();
    private List<Long> postIds = new ArrayList<Long>();
    private List<String> deptPathIds = new ArrayList<String>();
    private List<String> deptPathNames = new ArrayList<String>();
}
