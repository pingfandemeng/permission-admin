package com.example.permission.modules.system.notice.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.permission.modules.system.notice.entity.SysNotice;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface NoticeMapper extends BaseMapper<SysNotice> {

    /** 标记已读（重复标记忽略） */
    int insertRead(@Param("noticeId") Long noticeId, @Param("userId") Long userId);

    /** 某用户已读的公告ID */
    List<Long> selectReadNoticeIds(@Param("userId") Long userId);

    /** 某用户的未读公告数量（仅有效公告） */
    Long countUnread(@Param("userId") Long userId);
}
