package com.carrot.app.domain.auth.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.carrot.app.domain.auth.document.RefreshToken;
import com.carrot.app.domain.auth.dto.AuthTokenResponse;
import com.carrot.app.domain.auth.repository.RefreshTokenRepository;
import com.carrot.app.global.exception.TokenException;
import com.carrot.app.global.security.JwtUtil;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @InjectMocks
    private AuthService authService;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    @DisplayName("토큰 재발급 성공")
    void refresh_success() {
        // given
        String refreshToken = "valid_refresh_token";
        String email = "test@example.com";
        Long userId = 1L;
        String newAccessToken = "new_access_token";
        String newRefreshToken = "new_refresh_token";

        RefreshToken storedToken = RefreshToken.builder()
                .userId(userId)
                .refreshToken(refreshToken)
                .ttl(86400000L)
                .build();

        when(jwtUtil.validateToken(refreshToken)).thenReturn(true);
        when(refreshTokenRepository.findByRefreshToken(refreshToken)).thenReturn(Optional.of(storedToken));
        when(jwtUtil.getEmailFromToken(refreshToken)).thenReturn(email);
        when(jwtUtil.generateAccessToken(email)).thenReturn(newAccessToken);
        when(jwtUtil.generateRefreshToken(email)).thenReturn(newRefreshToken);
        when(jwtUtil.getRefreshExpiration()).thenReturn(86400000L);

        // when
        AuthTokenResponse response = authService.refresh(refreshToken);

        // then
        assertNotNull(response);
        assertEquals(newAccessToken, response.getAccessToken());
        assertEquals(newRefreshToken, response.getRefreshToken());

        verify(refreshTokenRepository).delete(storedToken);
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("토큰 재발급 실패 - 유효하지 않은 토큰")
    void refresh_fail_invalid_token() {
        // given
        String refreshToken = "invalid_refresh_token";
        when(jwtUtil.validateToken(refreshToken)).thenReturn(false);

        // when & then
        assertThrows(TokenException.class, () -> authService.refresh(refreshToken));
        verify(refreshTokenRepository, never()).findByRefreshToken(any());
    }

    @Test
    @DisplayName("토큰 재발급 실패 - Redis에 토큰 없음")
    void refresh_fail_token_not_found_in_redis() {
        // given
        String refreshToken = "valid_refresh_token_but_not_in_redis";
        when(jwtUtil.validateToken(refreshToken)).thenReturn(true);
        when(refreshTokenRepository.findByRefreshToken(refreshToken)).thenReturn(Optional.empty());

        // when & then
        assertThrows(TokenException.class, () -> authService.refresh(refreshToken));
    }

    @Test
    @DisplayName("토큰 검증 성공")
    void validate_success() {
        // given
        String token = "valid_token";
        when(jwtUtil.validateToken(token)).thenReturn(true);

        // when
        boolean result = authService.validate(token);

        // then
        assertTrue(result);
    }

    @Test
    @DisplayName("토큰 검증 실패")
    void validate_fail() {
        // given
        String token = "invalid_token";
        when(jwtUtil.validateToken(token)).thenReturn(false);

        // when
        boolean result = authService.validate(token);

        // then
        assertFalse(result);
    }
}
