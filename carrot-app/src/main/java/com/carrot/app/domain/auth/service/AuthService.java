package com.carrot.app.domain.auth.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.carrot.app.domain.auth.document.RefreshToken;
import com.carrot.app.domain.auth.dto.AuthTokenResponse;
import com.carrot.app.domain.auth.repository.RefreshTokenRepository;
import com.carrot.app.global.exception.TokenException;
import com.carrot.app.global.security.JwtUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final JwtUtil jwtUtil;
    private final RefreshTokenRepository refreshTokenRepository;

    // 1. 토큰 재발급
    public AuthTokenResponse refresh(String refreshToken) {
        // Validation logic needed
        if (!jwtUtil.validateToken(refreshToken)) {
            throw new TokenException("Invalid token");
        }

        // Redis 저장소에서 토큰 저장여부, 유효성 확인
        RefreshToken token = refreshTokenRepository.findByRefreshToken(refreshToken)
                .orElseThrow(() -> new TokenException("Refresh token not found"));

        // Extract user email/id
        String email = jwtUtil.getEmailFromToken(refreshToken);

        // Generate new tokens
        String newAccessToken = jwtUtil.generateAccessToken(email);
        String newRefreshToken = jwtUtil.generateRefreshToken(email); // Optional: Rotate refresh token

        log.info("### New refresh token: {}", newRefreshToken);
        // 기존 토큰 삭제
        refreshTokenRepository.deleteById(token.getRefreshToken());
        log.info("### Old refresh token deleted: {}", token.getRefreshToken());

        // 새토큰 저장
        refreshTokenRepository.save(RefreshToken.builder()
                .userId(token.getUserId()) // 기존 사용자 ID 재사용
                .refreshToken(newRefreshToken)
                .ttl(jwtUtil.getRefreshExpiration())
                .build());

        return AuthTokenResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRefreshToken)
                .build();
    }

    // 2. 토큰 검증
    public boolean validate(String token) {
        return jwtUtil.validateToken(token);
    }
}
