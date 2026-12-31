package com.example.permission.modules.workflow.service;

import com.example.permission.common.constant.Constants;
import com.example.permission.modules.system.org.mapper.DeptMapper;
import com.example.permission.modules.system.org.service.OrgService;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.mapper.WfSupportMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AssigneeResolver {

    private final UserMapper userMapper;
    private final WfSupportMapper supportMapper;
    private final DeptMapper deptMapper;
    private final OrgService orgService;

    public List<SysUser> resolve(ProcessNode node, WfInstance instance) {
        Map<Long, SysUser> map = new LinkedHashMap<Long, SysUser>();
        String type = node.getAssigneeType() == null ? "user" : node.getAssigneeType();
        if ("role".equals(type)) {
            addAll(map, supportMapper.selectEnabledUsersByRoleIds(node.getAssigneeIds()));
        } else if ("deptLeader".equals(type) || "parentLeader".equals(type) || "nLevelLeader".equals(type)
                || "specifiedDeptLeader".equals(type)) {
            Long deptId = resolveDept(type, node, instance);
            if (deptId != null) {
                addLeaders(map, deptId);
            }
        } else if ("deptPost".equals(type)) {
            addAll(map, deptMapper.selectUsersByDeptPost(node.getDeptId(), node.getPostId()));
        } else if (node.getAssigneeIds() != null) {
            for (Long userId : node.getAssigneeIds()) {
                addUser(map, userId);
            }
        }
        return new ArrayList<SysUser>(map.values());
    }

    public List<SysUser> preview(ProcessNode node, Long starterId) {
        WfInstance fake = new WfInstance();
        fake.setStarterId(starterId);
        fake.setStarterDeptId(deptMapper.selectPrimaryDeptId(starterId));
        return resolve(node, fake);
    }

    private Long resolveDept(String type, ProcessNode node, WfInstance instance) {
        if ("specifiedDeptLeader".equals(type)) {
            return node.getDeptId();
        }
        Long starterDept = instance.getStarterDeptId();
        if (starterDept == null) {
            starterDept = deptMapper.selectPrimaryDeptId(instance.getStarterId());
        }
        if (starterDept == null) {
            return null;
        }
        if ("parentLeader".equals(type)) {
            return orgService.parentDeptId(starterDept);
        }
        if ("nLevelLeader".equals(type)) {
            int level = node.getLeaderLevel() == null ? 1 : node.getLeaderLevel();
            return orgService.ancestorDeptId(starterDept, Math.max(level, 1));
        }
        return starterDept;
    }

    private void addLeaders(Map<Long, SysUser> map, Long deptId) {
        List<Long> ids = deptMapper.selectLeaderIds(deptId);
        if (ids == null) {
            return;
        }
        for (Long id : ids) {
            addUser(map, id);
        }
    }

    private void addAll(Map<Long, SysUser> map, List<SysUser> users) {
        if (users == null) {
            return;
        }
        for (SysUser user : users) {
            if (user != null && Constants.STATUS_NORMAL.equals(user.getStatus())) {
                map.put(user.getId(), user);
            }
        }
    }

    private void addUser(Map<Long, SysUser> map, Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user != null && Constants.STATUS_NORMAL.equals(user.getStatus())) {
            map.put(user.getId(), user);
        }
    }

    public String displayName(SysUser user) {
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }
}
