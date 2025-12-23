package com.carrot.app.domain.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assert.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.carrot.app.domain.auth.document.RefreshToken;
import com.carrot.app.domain.auth.repository.RefreshTokenRepository;
import com.carrot.app.domain.search.consumer.ProductIndexingConsumer;
import com.carrot.app.domain.search.repository.ProductSearchRepository;
import com.carrot.app.domain.user.entity.User;
import com.carrot.app.domain.user.repository.UserRepository;
import com.carrot.app.infra.email.EmailVerifyEvent;

import jakarta.servlet.http.Cookie;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class AuthControllerIntegrationTest {

    @Container
    static final GenericContainer<?> REDIS_CONTAINER = new GenericContainer<>(DockerImageName.parse("redis:alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS_CONTAINER::getHost);
        registry.add("spring.data.redis.port", () -> REDIS_CONTAINER.getMappedPort(6379));
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockBean
    private ProductSearchRepository productSearchRepository;

    @MockBean
    private ProductIndexingConsumer productIndexingConsumer;

    @MockBean
    private KafkaTemplate<String, EmailVerifyEvent> kafkaTemplate;

    private User testUser;
    private final String password = "Password123!";

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();

        testUser = User.builder()
                .email("test@example.com")
                .password(passwordEncoder.encode(password))
                .nickname("tester")
                .location("Seoul")
                .role(User.Role.ROLE_USER)
                .status(User.Status.ACTIVE)
                .build();
        userRepository.save(testUser);
    }

    @Test
    @DisplayName("로그인 성공 - 쿠키 발급 및 Redis 저장 확인")
    void login_Success() throws Exception {
        // when & then
        mockMvc.perform(post("/api/auth/login")
                .param("username", testUser.getEmail())
                .param("password", password)
                // 로그인할때 csrf Token이 필요하다.
                .with(csrf())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(status().is3xxRedirection())
                .andExpect(cookie().exists("accessToken"))
                .andExpect(cookie().exists("refreshToken"));

        // Redis 저장 확인
        assertThat(refreshTokenRepository.findAll()).isNotEmpty();
    }

    @Test
    @DisplayName("로그아웃 성공 - Redis 토큰 삭제 확인")
    void logout_Success() throws Exception {
        // given: 로그인하여 토큰 생성
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .param("username", testUser.getEmail())
                .param("password", password)
                .with(csrf())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED))
                .andReturn();

        Cookie refreshTokenCookie = loginResult.getResponse().getCookie("refreshToken");
        assertThat(refreshTokenCookie).isNotNull();
        assertThat(refreshTokenRepository.findAll()).isNotEmpty();

        // when: 로그아웃 요청
        mockMvc.perform(post("/api/auth/logout")
                .cookie(refreshTokenCookie)
                .with(csrf()))
                .andExpect(status().is3xxRedirection());

        // then: Redis에서 삭제 확인
        assertThat(refreshTokenRepository.findByRefreshToken(refreshTokenCookie.getValue())).isEmpty();
    }

    @Test
    @DisplayName("토큰 재발급 성공 - Redis 토큰 갱신 확인")
    void refresh_Success() throws Exception {
        // given: 로그인하여 토큰 생성
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .param("username", testUser.getEmail())
                .param("password", password)
                .with(csrf())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED))
                .andReturn();

        Cookie refreshTokenCookie = loginResult.getResponse().getCookie("refreshToken");
        String oldRefreshToken = refreshTokenCookie.getValue();

        // when: 재발급 요청
        mockMvc.perform(post("/api/auth/refresh")
                .cookie(refreshTokenCookie)
                .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(cookie().exists("refreshToken"));

        // then: Redis 확인 (기존 토큰 삭제, 새 토큰 저장)
        assertThat(refreshTokenRepository.findByRefreshToken(oldRefreshToken)).isEmpty();
        assertThat(refreshTokenRepository.findAll()).isNotEmpty();
    }

    @Test
    @DisplayName("토큰 검증 성공")
    void validate_Success() throws Exception {
        // given: 로그인하여 토큰 생성
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .param("username", testUser.getEmail())
                .param("password", password)
                .with(csrf())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED))
                .andReturn();

        Cookie accessTokenCookie = loginResult.getResponse().getCookie("accessToken");

        // when & then
        mockMvc.perform(post("/api/auth/validate")
                .cookie(accessTokenCookie)
                .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(true));
    }
}
