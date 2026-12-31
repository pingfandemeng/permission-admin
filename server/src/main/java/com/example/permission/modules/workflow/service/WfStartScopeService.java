package com.example.permission.modules.workflow.service;

import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.role.mapper.RoleMapper;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.entity.WfDefinitionVersion;
import com.example.permission.modules.workflow.support.WfJson;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 流程发起范围判断：全部 / 指定用户 / 指定角色
 */
@Service
@RequiredArgsConstructor
public class WfStartScopeService {

    private final RoleMapper roleMapper;
    private final WfJson wfJson;

    /** 判断用户是否在流程的发起范围内 */
    public boolean canStart(WfDefinitionVersion version, Long userId) {
        int scope = version.getStartScope() == null ? WfConstants.SCOPE_ALL : version.getStartScope();
        if (scope == WfConstants.SCOPE_ALL) {
            return true;
        }
        Map<String, Object> config = wfJson.readMap(version.getStartScopeConfig());
        if (scope == WfConstants.SCOPE_USER) {
            return containsId(config.get("userIds"), userId);
        }
        if (scope == WfConstants.SCOPE_ROLE) {
            List<Long> roleIds = roleMapper.selectRoleIdsByUserId(userId);
            if (roleIds == null) {
                return false;
            }
            for (Long roleId : roleIds) {
                if (containsId(config.get("roleIds"), roleId)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 校验用户是否在发起范围内，不在则抛 403 */
    public void checkStartScope(WfDefinitionVersion version, Long userId) {
        if (!canStart(version, userId)) {
            throw new ServiceException(403, "你不在该流程的发起范围内");
        }
    }

    private boolean containsId(Object raw, Long id) {
        if (!(raw instanceof List) || id == null) {
            return false;
        }
        for (Object item : (List<?>) raw) {
            if (item != null && id.toString().equals(String.valueOf(item))) {
                return true;
            }
        }
        return false;
    }
}
