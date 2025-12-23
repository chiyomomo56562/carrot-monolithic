package com.carrot.app.domain.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.carrot.app.domain.auth.document.RefreshToken;
import com.carrot.app.domain.auth.dto.AuthTokenResponse;
import com.carrot.app.domain.auth.repository.RefreshTokenRepository;
import com.carrot.app.domain.search.consumer.ProductIndexingConsumer;
import com.carrot.app.domain.search.repository.ProductSearchRepository;
import com.carrot.app.global.exception.TokenException;
import com.carrot.app.global.security.JwtUtil;
import com.carrot.app.infra.email.EmailVerifyEvent;

@SpringBootTest
@Testcontainers
class AuthServiceIntegrationTest {

    @Container
    static final GenericContainer<?> REDIS_CONTAINER = new GenericContainer<>(DockerImageName.parse("redis:alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS_CONTAINER::getHost);
        registry.add("spring.data.redis.port", () -> REDIS_CONTAINER.getMappedPort(6379));
    }

    @MockBean
    private ProductSearchRepository productSearchRepository;

    @MockBean
    private ProductIndexingConsumer productIndexingConsumer;

    @MockBean
    private KafkaTemplate<String, EmailVerifyEvent> kafkaTemplate;

    @Autowired
    private AuthService authService;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @BeforeEach
    void setUp() {
        // Clean up Redis before each test
        refreshTokenRepository.deleteAll();
    }

    @Test
    @DisplayName("RefreshToken 저장 및 재발급 통합 테스트")
    void refresh_IntegrationTest() {
        // given
        String email = "integration@test.com";
        String originalRefreshToken = jwtUtil.generateRefreshToken(email);
        Long userId = 100L;

        // 저장 (Repository를 통해 직접 저장하여 초기 상태 설정)
        RefreshToken savedToken = RefreshToken.builder()
                .userId(userId)
                .refreshToken(originalRefreshToken)
                .ttl(10000L)
                .build();
        refreshTokenRepository.save(savedToken);

        // check if exists in redis
        assertThat(refreshTokenRepository.findByRefreshToken(originalRefreshToken)).isPresent();

        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
        // when
        AuthTokenResponse response = authService.refresh(originalRefreshToken);

        // then
        // 1. 응답 확인
        assertThat(response).isNotNull();
        assertThat(response.getAccessToken()).isNotNull();
        assertThat(response.getRefreshToken()).isNotNull();
        assertThat(response.getRefreshToken()).isNotEqualTo(originalRefreshToken);

        // 2. 기존 토큰 삭제 확인
        assertThat(refreshTokenRepository.findByRefreshToken(originalRefreshToken)).isEmpty();

        // 3. 새 토큰 저장 확인
        assertThat(refreshTokenRepository.findByRefreshToken(response.getRefreshToken())).isPresent();
        RefreshToken newToken = refreshTokenRepository.findByRefreshToken(response.getRefreshToken()).get();
        assertThat(newToken.getUserId()).isEqualTo(userId);
    }

    @Test
    @DisplayName("존재하지 않는 RefreshToken으로 재발급 시 예외 발생")
    void refresh_Fail_NotFound() {
        // given
        String email = "notfound@test.com";
        String nonExistentToken = jwtUtil.generateRefreshToken(email);

        // when & then
        assertThrows(TokenException.class, () -> authService.refresh(nonExistentToken));
    }
}
