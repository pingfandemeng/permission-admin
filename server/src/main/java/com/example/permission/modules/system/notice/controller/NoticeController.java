package com.example.permission.modules.system.notice.controller;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.core.PageResult;
import com.example.permission.common.core.R;
import com.example.permission.modules.system.log.aspect.OperLog;
import com.example.permission.modules.system.notice.dto.NoticeDTO;
import com.example.permission.modules.system.notice.dto.NoticeQuery;
import com.example.permission.modules.system.notice.entity.SysNotice;
import com.example.permission.modules.system.notice.service.NoticeService;
import com.example.permission.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Tag(name = "10-通知公告")
@RestController
@RequestMapping("/system")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeService noticeService;

    @Operation(summary = "公告分页（管理端）")
    @PreAuthorize("@ss.hasPermi('system:notice:list')")
    @GetMapping("/notices")
    public R<PageResult<SysNotice>> list(@Validated NoticeQuery query) {
        return R.ok(noticeService.page(query));
    }

    @Operation(summary = "公告详情")
    @PreAuthorize("@ss.hasPermi('system:notice:query')")
    @GetMapping("/notices/{id}")
    public R<SysNotice> detail(@PathVariable Long id) {
        return R.ok(noticeService.detail(id));
    }

    @Operation(summary = "新增公告")
    @PreAuthorize("@ss.hasPermi('system:notice:add')")
    @OperLog(title = "通知公告", businessType = Constants.BUSINESS_INSERT)
    @PostMapping("/notices")
    public R<Long> add(@Validated @RequestBody NoticeDTO dto) {
        return R.ok(noticeService.add(dto));
    }

    @Operation(summary = "修改公告")
    @PreAuthorize("@ss.hasPermi('system:notice:edit')")
    @OperLog(title = "通知公告", businessType = Constants.BUSINESS_UPDATE)
    @PutMapping("/notices/{id}")
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody NoticeDTO dto) {
        noticeService.update(id, dto);
        return R.ok();
    }

    @Operation(summary = "删除公告（逗号分隔ID）")
    @PreAuthorize("@ss.hasPermi('system:notice:remove')")
    @OperLog(title = "通知公告", businessType = Constants.BUSINESS_DELETE)
    @DeleteMapping("/notices/{ids}")
    public R<Void> delete(@PathVariable String ids) {
        noticeService.deleteByIds(parseIds(ids));
        return R.ok();
    }

    // ---------------- 用户端（登录即可访问） ----------------

    @Operation(summary = "我的公告列表（已发布，含已读状态）")
    @GetMapping("/notices/my")
    public R<List<SysNotice>> myNotices() {
        return R.ok(noticeService.myNotices(requireUserId()));
    }

    @Operation(summary = "未读公告数量")
    @GetMapping("/notices/unread-count")
    public R<Long> unreadCount() {
        return R.ok(noticeService.unreadCount(requireUserId()));
    }

    @Operation(summary = "标记某条公告已读")
    @PostMapping("/notices/{id}/read")
    public R<Void> markRead(@PathVariable Long id) {
        noticeService.markRead(id, requireUserId());
        return R.ok();
    }

    @Operation(summary = "全部标记已读")
    @PostMapping("/notices/read-all")
    public R<Void> markAllRead() {
        noticeService.markAllRead(requireUserId());
        return R.ok();
    }

    private Long requireUserId() {
        Long userId = SecurityUtils.getUserId();
        if (userId == null) {
            throw new com.example.permission.common.exception.ServiceException(401, "未登录或登录已过期");
        }
        return userId;
    }

    private List<Long> parseIds(String ids) {
        List<Long> list = new ArrayList<>();
        if (ids == null || ids.trim().isEmpty()) {
            return list;
        }
        Arrays.stream(ids.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(s -> {
            try {
                list.add(Long.valueOf(s));
            } catch (NumberFormatException ignored) {
            }
        });
        return list;
    }
}
