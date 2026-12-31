package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.UpdateUtils;
import com.example.permission.common.util.TxAfterCommit;
import com.example.permission.modules.system.role.entity.SysRole;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.dto.WfPageQuery;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfRoleGrant;
import com.example.permission.modules.workflow.mapper.WfRoleGrantMapper;
import com.example.permission.modules.workflow.mapper.WfSupportMapper;
import com.example.permission.modules.workflow.support.WfJson;
import com.example.permission.modules.workflow.vo.WfRoleGrantVO;
import com.example.permission.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 角色权限申请：校验、判断高权限、审批通过后追加授权、临时权限回收
 */
@Service
@RequiredArgsConstructor
public class RoleApplyService {

    private static final Set<String> SENSITIVE_PREFIX = new HashSet<String>(Arrays.asList(
            "system:user:", "system:role:", "system:menu:", "workflow:definition:", "workflow:instance:terminate"
    ));

    private final RoleMapper roleMapper;
    private final UserMapper userMapper;
    private final WfSupportMapper supportMapper;
    private final WfRoleGrantMapper grantMapper;
    private final WfJson wfJson;
    private final TokenService tokenService;

    public Map<String, Object> validateAndEnrich(Map<String, Object> formData) {
        if (formData == null) {
            throw new ServiceException("请填写角色申请内容");
        }
        Long roleId = toLong(formData.get("roleId"));
        String reason = formData.get("reason") == null ? "" : String.valueOf(formData.get("reason")).trim();
        Integer grantType = toInt(formData.get("grantType"), 1);
        if (roleId == null) {
            throw new ServiceException("请选择申请角色");
        }
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("请填写申请原因");
        }
        if (grantType != 1 && grantType != 2) {
            throw new ServiceException("授权类型非法");
        }
        SysRole role = roleMapper.selectById(roleId);
        if (role == null || !Constants.STATUS_NORMAL.equals(role.getStatus())) {
            throw new ServiceException("申请角色不存在或已停用");
        }
        if (Constants.ROLE_ADMIN.equals(role.getRoleKey())) {
            throw new ServiceException("超级管理员角色不能通过普通流程申请");
        }
        if (grantType == 2) {
            LocalDateTime expire = parseTime(formData.get("expireTime"));
            if (expire == null || !expire.isAfter(LocalDateTime.now())) {
                throw new ServiceException("临时授权必须填写晚于当前时间的到期时间");
            }
            formData.put("expireTime", expire.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        }
        formData.put("roleId", roleId);
        formData.put("roleName", role.getRoleName());
        formData.put("reason", reason);
        formData.put("grantType", grantType);
        formData.put("highRisk", isHighRisk(role));
        return formData;
    }

    public boolean isHighRisk(SysRole role) {
        if (role == null) {
            return false;
        }
        List<String> perms = supportMapper.selectPermsByRoleId(role.getId());
        if (perms == null) {
            return false;
        }
        for (String perm : perms) {
            if (perm == null || perm.trim().isEmpty()) {
                continue;
            }
            String value = perm.trim();
            if (Constants.ALL_PERMISSION.equals(value)) {
                return true;
            }
            // 列表、查询属于只读能力，不视为高权限
            if (value.endsWith(":list") || value.endsWith(":query")) {
                continue;
            }
            for (String prefix : SENSITIVE_PREFIX) {
                if (value.startsWith(prefix)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Transactional(rollbackFor = Exception.class)
    public void grant(WfInstance instance) {
        Map<String, Object> form = wfJson.readMap(instance.getFormData());
        Long roleId = toLong(form.get("roleId"));
        SysUser user = userMapper.selectById(instance.getStarterId());
        SysRole role = roleId == null ? null : roleMapper.selectById(roleId);
        if (user == null || !Constants.STATUS_NORMAL.equals(user.getStatus())) {
            throw new ServiceException("申请人不存在或已停用，无法授权");
        }
        if (role == null || !Constants.STATUS_NORMAL.equals(role.getStatus())) {
            throw new ServiceException("申请角色不存在或已停用，无法授权");
        }
        if (Constants.ROLE_ADMIN.equals(role.getRoleKey())) {
            throw new ServiceException("禁止通过流程授予超级管理员角色");
        }
        WfRoleGrant exists = grantMapper.selectOne(new LambdaQueryWrapper<WfRoleGrant>()
                .eq(WfRoleGrant::getInstanceId, instance.getId())
                .eq(WfRoleGrant::getUserId, user.getId())
                .eq(WfRoleGrant::getRoleId, role.getId())
                .last("LIMIT 1"));
        if (exists != null && Integer.valueOf(WfConstants.GRANT_ACTIVE).equals(exists.getStatus())) {
            return;
        }
        int grantType = toInt(form.get("grantType"), 1);
        LocalDateTime expireTime = grantType == 2 ? parseTime(form.get("expireTime")) : null;
        if (grantType == 2 && (expireTime == null || !expireTime.isAfter(LocalDateTime.now()))) {
            throw new ServiceException("临时授权已过期，不能再生效");
        }
        boolean alreadyOwned = supportMapper.countUserRole(user.getId(), role.getId()) > 0;
        if (grantType == 1 && !alreadyOwned) {
            supportMapper.insertUserRole(user.getId(), role.getId());
        }
        LocalDateTime now = LocalDateTime.now();
        WfRoleGrant grant = exists == null ? new WfRoleGrant() : exists;
        grant.setInstanceId(instance.getId());
        grant.setUserId(user.getId());
        grant.setUserName(displayName(user));
        grant.setRoleId(role.getId());
        grant.setRoleName(role.getRoleName());
        grant.setGrantType(grantType);
        grant.setGrantReason(String.valueOf(form.get("reason")));
        grant.setAlreadyOwned(alreadyOwned ? 1 : 0);
        grant.setStartTime(now);
        grant.setExpireTime(expireTime);
        grant.setGrantTime(now);
        grant.setStatus(WfConstants.GRANT_ACTIVE);
        if (exists == null) {
            grant.setLockVersion(0);
            grantMapper.insert(grant);
        } else {
            UpdateUtils.requireUpdated(grantMapper.updateById(grant));
        }
        final Long userId = user.getId();
        TxAfterCommit.run(new Runnable() {
            @Override
            public void run() {
                tokenService.kickOutUser(userId);
            }
        });
    }

    @Transactional(rollbackFor = Exception.class)
    public void revokeExpired() {
        List<WfRoleGrant> grants = grantMapper.selectList(new LambdaQueryWrapper<WfRoleGrant>()
                .eq(WfRoleGrant::getStatus, WfConstants.GRANT_ACTIVE)
                .eq(WfRoleGrant::getGrantType, 2)
                .le(WfRoleGrant::getExpireTime, LocalDateTime.now()));
        for (WfRoleGrant grant : grants) {
            expireGrant(grant, "临时授权到期", null);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long grantId, String reason, Long operatorId) {
        WfRoleGrant grant = grantMapper.selectById(grantId);
        if (grant == null) {
            throw new ServiceException("授权记录不存在");
        }
        if (!Integer.valueOf(WfConstants.GRANT_ACTIVE).equals(grant.getStatus())) {
            throw new ServiceException("当前授权状态不能回收");
        }
        if (!expireGrant(grant, StringUtils.hasText(reason) ? reason : "管理员提前回收", operatorId)) {
            throw new ServiceException("数据已被修改，请刷新后重试");
        }
    }

    public PageResult<WfRoleGrantVO> page(WfPageQuery query) {
        LambdaQueryWrapper<WfRoleGrant> wrapper = new LambdaQueryWrapper<WfRoleGrant>();
        if (query.getStatus() != null) {
            wrapper.eq(WfRoleGrant::getStatus, query.getStatus());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.and(w -> w.like(WfRoleGrant::getUserName, query.getKeyword().trim())
                    .or().like(WfRoleGrant::getRoleName, query.getKeyword().trim()));
        }
        wrapper.orderByDesc(WfRoleGrant::getId);
        Page<WfRoleGrant> page = grantMapper.selectPage(new Page<WfRoleGrant>(
                query.getPageNum(), query.getPageSize()), wrapper);
        List<WfRoleGrantVO> rows = new ArrayList<WfRoleGrantVO>();
        for (WfRoleGrant grant : page.getRecords()) {
            rows.add(WfRoleGrantVO.from(grant));
        }
        return PageResult.of(rows, page.getTotal());
    }

    private boolean expireGrant(WfRoleGrant grant, String reason, Long operatorId) {
        grant.setStatus(operatorId == null ? WfConstants.GRANT_EXPIRED : WfConstants.GRANT_REVOKED);
        grant.setRevokeTime(LocalDateTime.now());
        grant.setRevokeReason(reason);
        grant.setRevokeUserId(operatorId);
        if (grantMapper.updateById(grant) <= 0) {
            return false;
        }
        // 临时授权不再写入永久关联；仅清理历史残留且没有永久来源的记录
        if (grant.getGrantType() != null && grant.getGrantType() == 2
                && (grant.getAlreadyOwned() == null || grant.getAlreadyOwned() == 0)) {
            Long permanent = grantMapper.selectCount(new LambdaQueryWrapper<WfRoleGrant>()
                    .eq(WfRoleGrant::getUserId, grant.getUserId())
                    .eq(WfRoleGrant::getRoleId, grant.getRoleId())
                    .eq(WfRoleGrant::getGrantType, 1)
                    .eq(WfRoleGrant::getStatus, WfConstants.GRANT_ACTIVE));
            if (permanent == null || permanent == 0) {
                supportMapper.deleteUserRole(grant.getUserId(), grant.getRoleId());
            }
        }
        final Long userId = grant.getUserId();
        TxAfterCommit.run(new Runnable() {
            @Override
            public void run() {
                tokenService.kickOutUser(userId);
            }
        });
        return true;
    }

    private String displayName(SysUser user) {
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }

    private Long toLong(Object value) {
        if (value == null || "".equals(String.valueOf(value))) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    private int toInt(Object value, int defaultValue) {
        if (value == null || "".equals(String.valueOf(value))) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private LocalDateTime parseTime(Object value) {
        if (value == null || !StringUtils.hasText(String.valueOf(value))) {
            return null;
        }
        String text = String.valueOf(value).replace('T', ' ');
        if (text.length() == 16) {
            text = text + ":00";
        }
        try {
            return LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            throw new ServiceException("到期时间格式不正确");
        }
    }
}
