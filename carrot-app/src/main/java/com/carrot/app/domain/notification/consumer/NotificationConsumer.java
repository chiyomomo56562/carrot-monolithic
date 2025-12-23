package com.carrot.app.domain.notification.consumer;

import com.carrot.app.domain.chat.dto.ChatEvent;
import com.carrot.app.infra.email.EmailService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationConsumer {

    private final RedisTemplate<String, Object> redisTemplate;
    private final EmailService emailService;

    private static final String COOLDOWN_KEY_PREFIX = "notification:cooldown:";
    // 30초 쿨타임 (Debouncing/Throttling)
    private static final Duration COOLDOWN_DURATION = Duration.ofSeconds(30);

    @KafkaListener(topics = "${spring.kafka.properties.topic.notification-request}", groupId = "notification-group")
    public void consume(ChatEvent event) {
        log.info("Received notification request: {}", event);

        // Debouncing Logic
        // Key: notification:cooldown:{recipientId}:{roomId}
        String cooldownKey = COOLDOWN_KEY_PREFIX + event.recipientId() + ":" + event.roomId();
        Boolean isCooldown = redisTemplate.hasKey(cooldownKey);

        if (Boolean.TRUE.equals(isCooldown)) {
            log.info("Notification skipped due to cooldown. Recipient: {}, Room: {}", event.recipientId(),
                    event.roomId());
            return;
        }

        // Send Notification
        sendNotification(event);

        // Set Cooldown
        redisTemplate.opsForValue().set(cooldownKey, "1", COOLDOWN_DURATION);
    }

    private void sendNotification(ChatEvent event) {
        // 실제 외부 통지 시스템 연동 (HTTP 호출 등)
        // 사용자에게 이메일을 보낸다.
        log.info(">> SENDING EMAIL NOTIFICATION to User {}: {}", event.recipientId(),
                event.content() != null ? event.content() : "사진을 보냈습니다.");
        emailService.sendEmail(event.recipientId(), event.content() != null ? event.content() : "사진을 보냈습니다.");
    }
}
