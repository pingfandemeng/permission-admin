package com.example.permission.modules.system.notice.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.notice.dto.NoticeDTO;
import com.example.permission.modules.system.notice.dto.NoticeQuery;
import com.example.permission.modules.system.notice.entity.SysNotice;
import com.example.permission.modules.system.notice.mapper.NoticeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 通知公告业务：管理端 CRUD + 用户端未读/已读
 */
@Service
@RequiredArgsConstructor
public class NoticeService {

    private final NoticeMapper noticeMapper;

    // ---------------- 管理端 ----------------

    public PageResult<SysNotice> page(NoticeQuery query) {
        LambdaQueryWrapper<SysNotice> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getTitle())) {
            wrapper.like(SysNotice::getTitle, query.getTitle().trim());
        }
        if (query.getNoticeType() != null) {
            wrapper.eq(SysNotice::getNoticeType, query.getNoticeType());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysNotice::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(SysNotice::getId);
        Page<SysNotice> page = noticeMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), wrapper);
        return PageResult.of(page);
    }

    public SysNotice detail(Long id) {
        SysNotice notice = noticeMapper.selectById(id);
        if (notice == null) {
            throw new ServiceException("公告不存在或已删除");
        }
        return notice;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long add(NoticeDTO dto) {
        checkType(dto.getNoticeType());
        checkStatus(dto.getStatus());
        SysNotice notice = new SysNotice();
        notice.setTitle(dto.getTitle().trim());
        notice.setContent(dto.getContent() == null ? "" : dto.getContent());
        notice.setNoticeType(dto.getNoticeType() == null ? Constants.NOTICE_TYPE_NOTIFY : dto.getNoticeType());
        notice.setStatus(dto.getStatus() == null ? Constants.STATUS_NORMAL : dto.getStatus());
        noticeMapper.insert(notice);
        return notice.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, NoticeDTO dto) {
        SysNotice notice = detail(id);
        checkType(dto.getNoticeType());
        checkStatus(dto.getStatus());
        notice.setTitle(dto.getTitle().trim());
        notice.setContent(dto.getContent() == null ? "" : dto.getContent());
        if (dto.getNoticeType() != null) {
            notice.setNoticeType(dto.getNoticeType());
        }
        if (dto.getStatus() != null) {
            notice.setStatus(dto.getStatus());
        }
        noticeMapper.updateById(notice);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        noticeMapper.deleteBatchIds(ids);
    }

    // ---------------- 用户端 ----------------

    /**
     * 当前用户可见的已发布公告（按 id 倒序），并标记是否已读
     */
    public List<SysNotice> myNotices(Long userId) {
        List<SysNotice> list = noticeMapper.selectList(new LambdaQueryWrapper<SysNotice>()
                .eq(SysNotice::getStatus, Constants.STATUS_NORMAL)
                .orderByDesc(SysNotice::getId)
                .last("LIMIT 50"));
        if (list.isEmpty()) {
            return list;
        }
        Set<Long> readIds = new HashSet<>(noticeMapper.selectReadNoticeIds(userId));
        for (SysNotice n : list) {
            n.setRead(readIds.contains(n.getId()));
        }
        return list;
    }

    /** 当前用户未读公告数量（用于首页铃铛角标），只统计有效且未读的公告 */
    public long unreadCount(Long userId) {
        Long count = noticeMapper.countUnread(userId);
        return count == null ? 0 : count;
    }

    /** 标记已读 */
    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long noticeId, Long userId) {
        detail(noticeId);
        noticeMapper.insertRead(noticeId, userId);
    }

    /** 全部标记已读 */
    @Transactional(rollbackFor = Exception.class)
    public void markAllRead(Long userId) {
        List<SysNotice> list = noticeMapper.selectList(new LambdaQueryWrapper<SysNotice>().eq(SysNotice::getStatus, Constants.STATUS_NORMAL));
        if (list.isEmpty()) {
            return;
        }
        for (SysNotice n : list) {
            noticeMapper.insertRead(n.getId(), userId);
        }
    }

    private void checkType(Integer noticeType) {
        if (noticeType != null && noticeType != Constants.NOTICE_TYPE_NOTIFY && noticeType != Constants.NOTICE_TYPE_NOTICE) {
            throw new ServiceException("公告类型非法");
        }
    }

    private void checkStatus(Integer status) {
        if (status != null && !Constants.STATUS_NORMAL.equals(status) && !Constants.STATUS_DISABLED.equals(status)) {
            throw new ServiceException("状态值非法");
        }
    }
}
