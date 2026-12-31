package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.NumberUtils;
import com.example.permission.modules.system.role.entity.SysRole;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.workflow.engine.ProcessNode;
import com.example.permission.modules.workflow.vo.WfOptionVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 工作流下拉选项与流程设计器审批人预览
 */
@Service
@RequiredArgsConstructor
public class WfOptionService {

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final AssigneeResolver assigneeResolver;

    public List<WfOptionVO> roleOptions() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getStatus, Constants.STATUS_NORMAL)
                .ne(SysRole::getRoleKey, Constants.ROLE_ADMIN)
                .orderByAsc(SysRole::getSort));
        return toRoleOptions(roles);
    }

    public List<WfOptionVO> userOptions() {
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getStatus, Constants.STATUS_NORMAL)
                .orderByAsc(SysUser::getId)
                .last("LIMIT 200"));
        List<WfOptionVO> list = new ArrayList<WfOptionVO>();
        for (SysUser user : users) {
            list.add(toUserOption(user));
        }
        return list;
    }

    public List<WfOptionVO> roleAdminOptions() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getStatus, Constants.STATUS_NORMAL)
                .orderByAsc(SysRole::getSort));
        return toRoleOptions(roles);
    }

    /** 流程设计器：按节点配置预览审批人 */
    public List<WfOptionVO> previewAssignees(Map<String, Object> body) {
        if (body == null) {
            throw new ServiceException("请求参数不能为空");
        }
        ProcessNode node = new ProcessNode();
        Object assigneeType = body.get("assigneeType");
        node.setAssigneeType(assigneeType == null ? null : String.valueOf(assigneeType));
        node.setDeptId(NumberUtils.requireLong(body.get("deptId"), "部门ID"));
        node.setPostId(NumberUtils.requireLong(body.get("postId"), "岗位ID"));
        node.setLeaderLevel(NumberUtils.requireInt(body.get("leaderLevel"), "审批层级"));
        Long starterId = NumberUtils.requireLong(body.get("starterId"), "发起人ID");
        List<SysUser> users = assigneeResolver.preview(node, starterId == null ? 1L : starterId);
        List<WfOptionVO> list = new ArrayList<WfOptionVO>();
        for (SysUser user : users) {
            list.add(toUserOption(user));
        }
        return list;
    }

    private List<WfOptionVO> toRoleOptions(List<SysRole> roles) {
        List<WfOptionVO> list = new ArrayList<WfOptionVO>();
        for (SysRole role : roles) {
            WfOptionVO vo = new WfOptionVO();
            vo.setId(role.getId());
            vo.setName(role.getRoleName());
            vo.setExtra(role.getRoleKey());
            list.add(vo);
        }
        return list;
    }

    private WfOptionVO toUserOption(SysUser user) {
        WfOptionVO vo = new WfOptionVO();
        vo.setId(user.getId());
        vo.setName(StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername());
        vo.setExtra(user.getUsername());
        return vo;
    }
}
