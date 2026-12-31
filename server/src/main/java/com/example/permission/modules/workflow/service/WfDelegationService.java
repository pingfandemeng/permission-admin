package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.UpdateUtils;
import com.example.permission.modules.system.user.entity.SysUser;
import com.example.permission.modules.system.user.mapper.UserMapper;
import com.example.permission.modules.workflow.dto.WfDelegationDTO;
import com.example.permission.modules.workflow.entity.WfDelegation;
import com.example.permission.modules.workflow.mapper.WfDelegationMapper;
import com.example.permission.modules.workflow.vo.WfDelegationVO;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WfDelegationService {

    private final WfDelegationMapper delegationMapper;
    private final UserMapper userMapper;

    public List<WfDelegationVO> mine() {
        LoginUser login = requireLogin();
        expireDue();
        List<WfDelegation> rows = delegationMapper.selectList(new LambdaQueryWrapper<WfDelegation>()
                .and(w -> w.eq(WfDelegation::getFromUserId, login.getUserId()).or().eq(WfDelegation::getToUserId, login.getUserId()))
                .orderByDesc(WfDelegation::getId));
        List<WfDelegationVO> list = new ArrayList<WfDelegationVO>();
        for (WfDelegation row : rows) {
            list.add(WfDelegationVO.from(row));
        }
        return list;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(WfDelegationDTO dto) {
        LoginUser login = requireLogin();
        if (login.getUserId().equals(dto.getToUserId())) {
            throw new ServiceException("不能委托给自己");
        }
        SysUser target = userMapper.selectById(dto.getToUserId());
        if (target == null || !Constants.STATUS_NORMAL.equals(target.getStatus())) {
            throw new ServiceException("受托人不存在或已停用");
        }
        LocalDateTime start = parse(dto.getStartTime());
        LocalDateTime end = parse(dto.getEndTime());
        if (!end.isAfter(start) || !end.isAfter(LocalDateTime.now())) {
            throw new ServiceException("委托结束时间必须晚于开始时间和当前时间");
        }
        Long reverse = delegationMapper.selectCount(new LambdaQueryWrapper<WfDelegation>()
                .eq(WfDelegation::getFromUserId, dto.getToUserId())
                .eq(WfDelegation::getToUserId, login.getUserId())
                .eq(WfDelegation::getStatus, 1)
                .gt(WfDelegation::getEndTime, LocalDateTime.now()));
        if (reverse != null && reverse > 0) {
            throw new ServiceException("不能相互委托");
        }
        Long overlap = delegationMapper.selectCount(new LambdaQueryWrapper<WfDelegation>()
                .eq(WfDelegation::getFromUserId, login.getUserId())
                .eq(WfDelegation::getStatus, 1)
                .lt(WfDelegation::getStartTime, end)
                .gt(WfDelegation::getEndTime, start)
                .and(w -> {
                    if (StringUtils.hasText(dto.getProcessKey())) {
                        w.eq(WfDelegation::getProcessKey, dto.getProcessKey()).or().isNull(WfDelegation::getProcessKey);
                    }
                }));
        if (overlap != null && overlap > 0) {
            throw new ServiceException("同一时段已有委托，请先撤销");
        }
        WfDelegation row = new WfDelegation();
        row.setFromUserId(login.getUserId());
        row.setFromUserName(display(login));
        row.setToUserId(target.getId());
        row.setToUserName(StringUtils.hasText(target.getNickname()) ? target.getNickname() : target.getUsername());
        row.setProcessKey(StringUtils.hasText(dto.getProcessKey()) ? dto.getProcessKey().trim() : null);
        row.setStartTime(start);
        row.setEndTime(end);
        row.setStatus(1);
        row.setRemark(dto.getRemark() == null ? "" : dto.getRemark());
        row.setCreateTime(LocalDateTime.now());
        row.setUpdateTime(LocalDateTime.now());
        delegationMapper.insert(row);
        return row.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long id) {
        LoginUser login = requireLogin();
        WfDelegation row = delegationMapper.selectById(id);
        if (row == null || !login.getUserId().equals(row.getFromUserId())) {
            throw new ServiceException("委托记录不存在");
        }
        row.setStatus(2);
        UpdateUtils.requireUpdated(delegationMapper.updateById(row));
    }

    public WfDelegation match(Long fromUserId, String processKey) {
        expireDue();
        LocalDateTime now = LocalDateTime.now();
        List<WfDelegation> list = delegationMapper.selectList(new LambdaQueryWrapper<WfDelegation>()
                .eq(WfDelegation::getFromUserId, fromUserId)
                .eq(WfDelegation::getStatus, 1)
                .le(WfDelegation::getStartTime, now)
                .gt(WfDelegation::getEndTime, now)
                .orderByDesc(WfDelegation::getId));
        for (WfDelegation item : list) {
            if (!StringUtils.hasText(item.getProcessKey()) || item.getProcessKey().equals(processKey)) {
                return item;
            }
        }
        return null;
    }

    public void expireDue() {
        List<WfDelegation> list = delegationMapper.selectList(new LambdaQueryWrapper<WfDelegation>()
                .eq(WfDelegation::getStatus, 1)
                .le(WfDelegation::getEndTime, LocalDateTime.now()));
        for (WfDelegation item : list) {
            item.setStatus(3);
            // 批量过期按尽力而为处理：并发冲突仅跳过该条，不影响其余记录
            if (delegationMapper.updateById(item) <= 0) {
                continue;
            }
        }
    }

    private LocalDateTime parse(String text) {
        String value = text.replace('T', ' ');
        if (value.length() == 16) {
            value = value + ":00";
        }
        try {
            return LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            throw new ServiceException("时间格式不正确");
        }
    }

    private LoginUser requireLogin() {
        LoginUser login = SecurityUtils.getLoginUser();
        if (login == null) {
            throw new ServiceException(401, "未登录或登录已过期");
        }
        return login;
    }

    private String display(LoginUser login) {
        return StringUtils.hasText(login.getNickname()) ? login.getNickname() : login.getUsername();
    }
}
