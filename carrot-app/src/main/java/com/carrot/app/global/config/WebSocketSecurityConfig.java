package com.carrot.app.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.socket.EnableWebSocketSecurity;
import org.springframework.security.messaging.access.intercept.MessageMatcherDelegatingAuthorizationManager;

/**
 * WebSocket 메시지 레벨의 보안 설정 (STOMP Authorization)
 */
@Configuration
@EnableWebSocketSecurity
public class WebSocketSecurityConfig {

    @Bean
    public AuthorizationManager<Message<?>> messageAuthorizationManager(
            MessageMatcherDelegatingAuthorizationManager.Builder messages) {
        messages
                // 메시지 타입에 따른 권한 설정
                .anyMessage().permitAll(); // 모든 메시지 허용 (Handshake, Subscribe, Send)

        return messages.build();
    }

    @Bean
    public boolean sameOriginDisabled() {
        return false;
    }
}