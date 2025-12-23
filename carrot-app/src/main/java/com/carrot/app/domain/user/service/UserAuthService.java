package com.carrot.app.domain.user.service;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.carrot.app.domain.user.dto.UserSignUpRequest;
import com.carrot.app.domain.user.dto.UserSignUpResponse;
import com.carrot.app.domain.user.entity.User;
import com.carrot.app.domain.user.repository.UserRepository;
import com.carrot.app.global.exception.EmailAlreadyExistsException;
import com.carrot.app.global.exception.EmailVerifyError;
import com.carrot.app.global.exception.NicknameAlreadyExistsException;
import com.carrot.app.infra.s3.S3Service;

import java.util.concurrent.TimeUnit;

import com.carrot.app.infra.email.EmailVerifyEvent;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserAuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final S3Service s3Service;
    private final KafkaTemplate<String, EmailVerifyEvent> kafkaTemplate;
    private final RedisTemplate<String, String> redisTemplate;

    // 회원가입
    @Transactional
    public UserSignUpResponse signup(UserSignUpRequest userSignUpRequest, MultipartFile profileImage) {
        if (userRepository.findByEmail(userSignUpRequest.getEmail()).isPresent()) {
            throw new EmailAlreadyExistsException("Email already exists: " + userSignUpRequest.getEmail());
        }

        if (userRepository.findByNickname(userSignUpRequest.getNickname()).isPresent()) {
            throw new NicknameAlreadyExistsException("Nickname already exists: " + userSignUpRequest.getNickname());
        }

        // 파일 업로드
        String profileImageUrl = null;
        if (profileImage != null && !profileImage.isEmpty()) {
            profileImageUrl = s3Service.uploadOptimizedImage(profileImage);
        }

        User user = User.builder()
                .email(userSignUpRequest.getEmail())
                .password(passwordEncoder.encode(userSignUpRequest.getPassword()))
                .nickname(userSignUpRequest.getNickname())
                .location(userSignUpRequest.getLocation())
                .profileImageUrl(profileImageUrl)
                .status(User.Status.PENDING)
                .build();

        userRepository.save(user);

        // 토큰 생성
        String token = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(token, user.getEmail(), 24L, TimeUnit.HOURS);

        // 유저 회원 가입 시 이메일 전송을 해야함.
        kafkaTemplate.send("email-verify", new EmailVerifyEvent(user.getEmail(), token));

        return UserSignUpResponse.from(user);
    }

    // 이메일 중복 확인
    @Transactional(readOnly = true)
    public boolean checkEmailDuplicate(String email) {
        return userRepository.findByEmail(email).isPresent();
    }

    // 닉네임 중복 확인
    @Transactional(readOnly = true)
    public boolean checkNicknameDuplicate(String nickname) {
        return userRepository.findByNickname(nickname).isPresent();
    }

    // 이메일 인증
    @Transactional
    public void verifyEmail(String token) {
        String email = redisTemplate.opsForValue().get(token);
        if (email == null) {
            throw new EmailVerifyError("Invalid token");
        }
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new EmailVerifyError("User not found with email: " + email));
        user.setStatus(User.Status.ACTIVE);
        redisTemplate.delete(token);
    }
}
