package com.carrot.app.infra.kafka.consumer;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.carrot.app.infra.email.EmailService;
import com.carrot.app.infra.email.EmailVerifyEvent;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class EmailEventConsumer {

    private final EmailService emailService;

    @KafkaListener(topics = "email-verify", groupId = "email-group")
    public void consume(EmailVerifyEvent event) {
        // 실제 메일 발송 서비스 호출
        emailService.sendVerificationEmail(event.email(), event.token().toString());
    }
}
