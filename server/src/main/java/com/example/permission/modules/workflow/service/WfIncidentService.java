package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.common.util.UpdateUtils;
import com.example.permission.modules.workflow.dto.WfPageQuery;
import com.example.permission.modules.workflow.entity.WfIncident;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.mapper.WfIncidentMapper;
import com.example.permission.modules.workflow.vo.WfIncidentVO;
import com.example.permission.security.LoginUser;
import com.example.permission.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WfIncidentService {

    private final WfIncidentMapper incidentMapper;

    public void open(WfInstance instance, String type, String title, String detail, String nodeId, Long taskId, Long eventId) {
        Long exists = incidentMapper.selectCount(new LambdaQueryWrapper<WfIncident>()
                .eq(WfIncident::getInstanceId, instance.getId())
                .eq(WfIncident::getIncidentType, type)
                .eq(WfIncident::getStatus, 0));
        if (exists != null && exists > 0) {
            return;
        }
        WfIncident incident = new WfIncident();
        incident.setInstanceId(instance.getId());
        incident.setTaskId(taskId);
        incident.setEventId(eventId);
        incident.setIncidentType(type);
        incident.setTitle(title);
        incident.setDetail(trim(detail));
        incident.setNodeId(nodeId);
        incident.setStatus(0);
        incident.setLockVersion(0);
        incident.setCreateTime(LocalDateTime.now());
        incident.setUpdateTime(LocalDateTime.now());
        incidentMapper.insert(incident);
    }

    public PageResult<WfIncidentVO> page(WfPageQuery query) {
        LambdaQueryWrapper<WfIncident> wrapper = new LambdaQueryWrapper<WfIncident>();
        if (query.getStatus() != null) {
            wrapper.eq(WfIncident::getStatus, query.getStatus());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(WfIncident::getTitle, query.getKeyword().trim());
        }
        wrapper.orderByDesc(WfIncident::getId);
        Page<WfIncident> page = incidentMapper.selectPage(new Page<WfIncident>(query.getPageNum(), query.getPageSize()), wrapper);
        List<WfIncidentVO> rows = new ArrayList<WfIncidentVO>();
        for (WfIncident incident : page.getRecords()) {
            rows.add(WfIncidentVO.from(incident));
        }
        return PageResult.of(rows, page.getTotal());
    }

    @Transactional(rollbackFor = Exception.class)
    public void claim(Long id) {
        WfIncident incident = require(id);
        LoginUser login = SecurityUtils.getLoginUser();
        incident.setStatus(1);
        incident.setOwnerId(login.getUserId());
        incident.setOwnerName(StringUtils.hasText(login.getNickname()) ? login.getNickname() : login.getUsername());
        UpdateUtils.requireUpdated(incidentMapper.updateById(incident));
    }

    @Transactional(rollbackFor = Exception.class)
    public void close(Long id, String note) {
        if (!StringUtils.hasText(note)) {
            throw new ServiceException("关闭异常必须填写处理说明");
        }
        WfIncident incident = require(id);
        incident.setStatus(2);
        incident.setHandleNote(note.trim());
        UpdateUtils.requireUpdated(incidentMapper.updateById(incident));
    }

    public WfIncident require(Long id) {
        WfIncident incident = incidentMapper.selectById(id);
        if (incident == null) {
            throw new ServiceException("异常记录不存在");
        }
        return incident;
    }

    private String trim(String detail) {
        if (detail == null) {
            return null;
        }
        return detail.length() > 500 ? detail.substring(0, 500) : detail;
    }
}
