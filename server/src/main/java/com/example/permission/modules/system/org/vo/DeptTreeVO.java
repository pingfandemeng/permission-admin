package com.example.permission.modules.system.org.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class DeptTreeVO {
    private Long id;
    private Long parentId;
    private String deptName;
    private String deptCode;
    private Integer sort;
    private Integer status;
    private String remark;
    private List<Long> leaderIds = new ArrayList<Long>();
    private List<String> leaderNames = new ArrayList<String>();
    private List<DeptTreeVO> children = new ArrayList<DeptTreeVO>();
}
