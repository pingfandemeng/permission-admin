package com.example.permission.modules.workflow.task;

import com.example.permission.modules.workflow.service.RoleApplyService;
import com.example.permission.modules.workflow.service.WfEventService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WfScheduleTask {

    private final WfEventService eventService;
    private final RoleApplyService roleApplyService;

    @Scheduled(fixedDelay = 30000)
    public void retryEvents() {
        eventService.retryDueEvents();
    }

    @Scheduled(fixedDelay = 60000)
    public void revokeExpiredGrants() {
        roleApplyService.revokeExpired();
    }
}
