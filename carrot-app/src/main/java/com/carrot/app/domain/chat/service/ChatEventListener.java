package com.carrot.app.domain.chat.service;

import com.carrot.app.domain.chat.document.ChatMessage;

import com.carrot.app.domain.chat.dto.ChatEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class ChatEventListener {

    private final RedisPublisher redisPublisher;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    private final ChannelTopic channelTopic = new ChannelTopic("chatroom");

    @Value("${spring.kafka.properties.topic.notification-request}")
    private String notificationTopic;

    // phase를 AFTER_COMMIT으로 설정하면 DB 저장이 성공했을 때만 실행됩니다.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleChatEvent(ChatEvent event) {
        ChatMessage message = ChatMessage.builder()
                .id(event.id()) // event.id()가 String이라면 toString() 불필요
                .roomId(event.roomId())
                .senderId(event.senderId())
                .content(event.content())
                .type(event.type())
                .imageUrl(event.imageUrl())
                .isRead(false)
                .createdAt(event.createdAt())
                .build();

        redisPublisher.publish(channelTopic, message);
        kafkaTemplate.send(notificationTopic, event);
    }
}
