package com.example.permission.modules.workflow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.permission.modules.workflow.entity.WfMessage;
import com.example.permission.modules.workflow.mapper.WfMessageMapper;
import com.example.permission.modules.workflow.vo.WfMessageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WfMessageService {

    private final WfMessageMapper messageMapper;

    public void send(Long instanceId, Long taskId, Long ccId, int type, String title, String content,
                     Long senderId, String senderName, Long receiverId, String receiverName, String dedupKey) {
        WfMessage message = new WfMessage();
        message.setMessageNo("MSG" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        message.setInstanceId(instanceId);
        message.setTaskId(taskId);
        message.setCcId(ccId);
        message.setMessageType(type);
        message.setTitle(title);
        message.setContent(content);
        message.setSenderId(senderId);
        message.setSenderName(senderName);
        message.setReceiverId(receiverId);
        message.setReceiverName(receiverName);
        message.setChannel(1);
        message.setSendStatus(2);
        message.setSendTime(LocalDateTime.now());
        message.setIsRead(0);
        message.setRetryCount(0);
        message.setDedupKey(dedupKey);
        try {
            messageMapper.insert(message);
        } catch (DuplicateKeyException ignored) {
            // 同一业务动作只通知一次
        }
    }

    public long unreadCount(Long userId) {
        Long count = messageMapper.selectCount(new LambdaQueryWrapper<WfMessage>()
                .eq(WfMessage::getReceiverId, userId)
                .eq(WfMessage::getIsRead, 0));
        return count == null ? 0 : count;
    }

    public List<WfMessageVO> myMessages(Long userId) {
        List<WfMessage> messages = messageMapper.selectList(new LambdaQueryWrapper<WfMessage>()
                .eq(WfMessage::getReceiverId, userId)
                .orderByDesc(WfMessage::getId)
                .last("LIMIT 50"));
        List<WfMessageVO> result = new ArrayList<WfMessageVO>();
        for (WfMessage message : messages) {
            result.add(WfMessageVO.from(message));
        }
        return result;
    }

    public void markRead(Long id, Long userId) {
        messageMapper.update(null, new LambdaUpdateWrapper<WfMessage>()
                .eq(WfMessage::getId, id)
                .eq(WfMessage::getReceiverId, userId)
                .eq(WfMessage::getIsRead, 0)
                .set(WfMessage::getIsRead, 1)
                .set(WfMessage::getReadTime, LocalDateTime.now()));
    }

    public void markAllRead(Long userId) {
        messageMapper.update(null, new LambdaUpdateWrapper<WfMessage>()
                .eq(WfMessage::getReceiverId, userId)
                .eq(WfMessage::getIsRead, 0)
                .set(WfMessage::getIsRead, 1)
                .set(WfMessage::getReadTime, LocalDateTime.now()));
    }
}
