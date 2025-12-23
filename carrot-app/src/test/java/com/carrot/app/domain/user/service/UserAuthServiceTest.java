package com.carrot.app.domain.user.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import com.carrot.app.domain.user.dto.UserSignUpRequest;
import com.carrot.app.domain.user.dto.UserSignUpResponse;
import com.carrot.app.domain.user.entity.User;
import com.carrot.app.domain.user.repository.UserRepository;
import com.carrot.app.global.exception.EmailAlreadyExistsException;
import com.carrot.app.global.exception.EmailVerifyError;
import com.carrot.app.global.exception.NicknameAlreadyExistsException;
import com.carrot.app.infra.email.EmailVerifyEvent;
import com.carrot.app.infra.s3.S3Service;

@ExtendWith(MockitoExtension.class)
class UserAuthServiceTest {

    @InjectMocks
    private UserAuthService userAuthService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private S3Service s3Service;

    @Mock
    private KafkaTemplate<String, EmailVerifyEvent> kafkaTemplate;

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Test
    @DisplayName("회원가입 성공 - 프로필 이미지 없음")
    void signup_success_no_image() {
        // given
        UserSignUpRequest request = UserSignUpRequest.builder()
                .email("test@example.com")
                .password("password")
                .nickname("nickname")
                .location("Seoul")
                .build();

        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.empty());
        when(userRepository.findByNickname(request.getNickname())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(request.getPassword())).thenReturn("encodedPassword");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // when
        UserSignUpResponse response = userAuthService.signup(request, null);

        // then
        assertNotNull(response);
        assertEquals(request.getEmail(), response.getEmail());
        assertEquals(request.getNickname(), response.getNickname());

        verify(userRepository).save(any(User.class));
        verify(kafkaTemplate).send(eq("email-verify"), any(EmailVerifyEvent.class));
        verify(valueOperations).set(anyString(), eq(request.getEmail()), eq(24L), eq(TimeUnit.HOURS));
    }

    @Test
    @DisplayName("회원가입 성공 - 프로필 이미지 포함")
    void signup_success_with_image() {
        // given
        UserSignUpRequest request = UserSignUpRequest.builder()
                .email("test@example.com")
                .password("password")
                .nickname("nickname")
                .location("Seoul")
                .build();
        MultipartFile image = mock(MultipartFile.class);
        String imageUrl = "http://s3.url/image.jpg";

        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.empty());
        when(userRepository.findByNickname(request.getNickname())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(request.getPassword())).thenReturn("encodedPassword");
        when(image.isEmpty()).thenReturn(false);
        when(s3Service.uploadOptimizedImage(image)).thenReturn(imageUrl);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // when
        UserSignUpResponse response = userAuthService.signup(request, image);

        // then
        assertEquals(request.getEmail(), response.getEmail());
        assertEquals(request.getNickname(), response.getNickname());
        verify(s3Service).uploadOptimizedImage(image);
    }

    @Test
    @DisplayName("회원가입 실패 - 이메일 중복")
    void signup_fail_email_duplicate() {
        // given
        UserSignUpRequest request = UserSignUpRequest.builder()
                .email("exist@example.com")
                .build();

        when(userRepository.findByEmail(request.getEmail()))
                .thenReturn(Optional.of(User.builder().email(request.getEmail()).build()));

        // when & then
        assertThrows(EmailAlreadyExistsException.class, () -> userAuthService.signup(request, null));
    }

    @Test
    @DisplayName("회원가입 실패 - 닉네임 중복")
    void signup_fail_nickname_duplicate() {
        // given
        UserSignUpRequest request = UserSignUpRequest.builder()
                .email("test@example.com")
                .nickname("existNick")
                .build();

        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.empty());
        when(userRepository.findByNickname(request.getNickname()))
                .thenReturn(Optional.of(User.builder().nickname(request.getNickname()).build()));

        // when & then
        assertThrows(NicknameAlreadyExistsException.class, () -> userAuthService.signup(request, null));
    }

    @Test
    @DisplayName("이메일 인증 성공")
    void verifyEmail_success() {
        // given
        String token = "valid_token";
        String email = "test@example.com";
        User user = User.builder().email(email).status(User.Status.PENDING).build();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(token)).thenReturn(email);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));

        // when
        userAuthService.verifyEmail(token);

        // then
        assertEquals(User.Status.ACTIVE, user.getStatus());
        verify(redisTemplate).delete(token);
    }

    @Test
    @DisplayName("이메일 인증 실패 - 유효하지 않은 토큰")
    void verifyEmail_fail_invalid_token() {
        // given
        String token = "invalid_token";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(token)).thenReturn(null);

        // when & then
        assertThrows(EmailVerifyError.class, () -> userAuthService.verifyEmail(token));
    }

    @Test
    @DisplayName("이메일 인증 실패 - 사용자 없음")
    void verifyEmail_fail_user_not_found() {
        // given
        String token = "valid_token";
        String email = "notfound@example.com";

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(token)).thenReturn(email);
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        // when & then
        assertThrows(EmailVerifyError.class, () -> userAuthService.verifyEmail(token));
    }

    @Test
    @DisplayName("회원가입 실패 - S3 이미지 업로드 중 오류 발생")
    void signup_fail_s3_upload_error() {
        // given
        UserSignUpRequest request = UserSignUpRequest.builder()
                .email("test@example.com")
                .password("password")
                .nickname("nickname")
                .build();
        MultipartFile image = mock(MultipartFile.class);

        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(userRepository.findByNickname(anyString())).thenReturn(Optional.empty());
        when(image.isEmpty()).thenReturn(false);

        // S3 서비스에서 런타임 예외 발생 시뮬레이션
        when(s3Service.uploadOptimizedImage(image))
                .thenThrow(new RuntimeException("S3 upload failed"));

        // when & then
        assertThrows(RuntimeException.class, () -> userAuthService.signup(request, image));
        // S3 실패 시 DB 저장이 일어나지 않아야 함 (트랜잭션 설정에 따라 다름)
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("회원가입 실패 - Kafka 메시지 전송 실패")
    void signup_fail_kafka_delivery_error() {
        // given
        UserSignUpRequest request = UserSignUpRequest.builder()
                .email("test@example.com")
                .password("password")
                .nickname("nickname")
                .build();

        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(userRepository.findByNickname(anyString())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");

        // DB 저장까지 성공해야 Kafka 전송 단계로 넘어감
        when(userRepository.save(any(User.class))).thenReturn(null);
        // Redis 설정도 필요하다면 추가
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // Kafka 전송 실패 시뮬레이션
        when(kafkaTemplate.send(eq("email-verify"), any(EmailVerifyEvent.class)))
                .thenThrow(new RuntimeException("Kafka connection error"));

        // when & then
        assertThrows(RuntimeException.class, () -> userAuthService.signup(request, null));
    }

    @Test
    @DisplayName("이메일 인증 실패 - Redis 연결 오류")
    void verifyEmail_fail_redis_connection_error() {
        // given
        String token = "valid_token";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // Redis 조회 시 오류 발생 시뮬레이션
        when(valueOperations.get(token)).thenThrow(new RuntimeException("Redis down"));

        // when & then
        assertThrows(RuntimeException.class, () -> userAuthService.verifyEmail(token));
    }
}
