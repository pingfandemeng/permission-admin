package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.permission.modules.workflow.constant.WfConstants;
import com.example.permission.modules.workflow.entity.WfInstance;
import com.example.permission.modules.workflow.entity.WfTask;
import com.example.permission.modules.workflow.mapper.WfInstanceMapper;
import com.example.permission.modules.workflow.mapper.WfTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WfReminderService {

    private final WfTaskMapper taskMapper;
    private final WfInstanceMapper instanceMapper;
    private final WfMessageService messageService;
    private final WfDelegationService delegationService;

    public void scan() {
        delegationService.expireDue();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime escalateBefore = now.minusHours(24);
        List<WfTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<WfTask>()
                .eq(WfTask::getStatus, WfConstants.TASK_PENDING)
                .isNotNull(WfTask::getDueTime)
                // 只捞取已到提醒条件的任务，避免未到期任务占满 LIMIT 造成后面的任务永远扫不到
                .and(w -> w
                        .and(stage0 -> stage0
                                .and(st -> st.isNull(WfTask::getRemindStage).or().eq(WfTask::getRemindStage, 0))
                                .and(t -> t
                                        .and(ex -> ex.isNotNull(WfTask::getRemindBeforeTime)
                                                .le(WfTask::getRemindBeforeTime, now))
                                        .or(du -> du.le(WfTask::getDueTime, now))))
                        .or(stage1 -> stage1.eq(WfTask::getRemindStage, 1).le(WfTask::getDueTime, now))
                        .or(stage2 -> stage2.eq(WfTask::getRemindStage, 2).lt(WfTask::getDueTime, escalateBefore)))
                .orderByAsc(WfTask::getDueTime)
                .last("LIMIT 100"));
        for (WfTask task : tasks) {
            WfInstance instance = instanceMapper.selectById(task.getInstanceId());
            if (instance == null || instance.getStatus() == null || instance.getStatus() != WfConstants.INST_RUNNING) {
                continue;
            }
            int stage = task.getRemindStage() == null ? 0 : task.getRemindStage();
            if (stage < 1 && task.getRemindBeforeTime() != null && !now.isBefore(task.getRemindBeforeTime()) && now.isBefore(task.getDueTime())) {
                send(instance, task, WfConstants.MSG_TIMEOUT, "审批即将超时", "before");
                task.setRemindStage(1);
                // 后台扫描按尽力而为处理：并发冲突跳过该任务
                if (taskMapper.updateById(task) <= 0) {
                    continue;
                }
            } else if (stage < 2 && !now.isBefore(task.getDueTime())) {
                send(instance, task, WfConstants.MSG_TIMEOUT, "审批已超时", "due");
                task.setRemindStage(2);
                if (taskMapper.updateById(task) <= 0) {
                    continue;
                }
            } else if (stage < 3 && task.getDueTime() != null && now.isAfter(task.getDueTime().plusHours(24))) {
                send(instance, task, WfConstants.MSG_TIMEOUT, "审批超时未处理", "escalate");
                task.setRemindStage(3);
                if (taskMapper.updateById(task) <= 0) {
                    continue;
                }
            }
        }
    }

    private void send(WfInstance instance, WfTask task, int type, String title, String stage) {
        messageService.send(instance.getId(), task.getId(), null, type, title, instance.getTitle(),
                null, "系统", task.getAssigneeId(), task.getAssigneeName(),
                "timeout:" + task.getId() + ":" + stage + ":" + task.getDueTime());
    }
}
