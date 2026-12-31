package com.example.permission.modules.workflow.service;

import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.entity.WfEvent;
import com.example.permission.modules.workflow.mapper.WfEventMapper;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.support.WfJson;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WfEventServiceRecoverTest {

    private WfEvent staleRunningEvent(int retryCount) {
        WfEvent event = new WfEvent();
        event.setId(1L);
        event.setStatus(WfConstants.EVENT_RUNNING);
        event.setRetryCount(retryCount);
        event.setMaxRetryCount(5);
        event.setLockExpireTime(LocalDateTime.now().minusMinutes(1));
        return event;
    }

    private WfEventService newService(WfEventMapper eventMapper) {
        return new WfEventService(eventMapper, mock(WfInstanceMapper.class),
                mock(RoleApplyService.class), mock(WfMessageService.class), mock(WfJson.class));
    }

    @Test
    void recoverStaleRunningResetsToRetryAndCountsAttempt() {
        WfEventMapper eventMapper = mock(WfEventMapper.class);
        WfEvent event = staleRunningEvent(0);
        when(eventMapper.selectList(any())).thenReturn(Collections.singletonList(event));
        when(eventMapper.updateById(any(WfEvent.class))).thenReturn(1);

        newService(eventMapper).recoverStaleRunning();

        assertEquals(WfConstants.EVENT_RETRY, event.getStatus().intValue());
        assertEquals(1, event.getRetryCount().intValue());
        verify(eventMapper).updateById(event);
    }

    @Test
    void recoverStaleRunningMarksDeadWhenRetryExhausted() {
        WfEventMapper eventMapper = mock(WfEventMapper.class);
        WfEvent event = staleRunningEvent(4);
        when(eventMapper.selectList(any())).thenReturn(Collections.singletonList(event));
        when(eventMapper.updateById(any(WfEvent.class))).thenReturn(1);

        newService(eventMapper).recoverStaleRunning();

        assertEquals(WfConstants.EVENT_DEAD, event.getStatus().intValue());
        assertEquals(5, event.getRetryCount().intValue());
        verify(eventMapper).updateById(event);
    }

    @Test
    void recoverStaleRunningSkipsWhenUpdateConflict() {
        WfEventMapper eventMapper = mock(WfEventMapper.class);
        when(eventMapper.selectList(any())).thenReturn(Collections.<WfEvent>emptyList());

        newService(eventMapper).recoverStaleRunning();

        verify(eventMapper, never()).updateById(any(WfEvent.class));
    }
}
