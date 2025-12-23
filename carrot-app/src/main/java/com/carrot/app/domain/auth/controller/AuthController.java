package com.carrot.app.domain.auth.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.carrot.app.domain.auth.dto.AccessTokenResponse;
import com.carrot.app.domain.auth.dto.AuthTokenResponse;
import com.carrot.app.domain.auth.service.AuthService;
import com.carrot.app.global.exception.TokenException;
import com.carrot.app.global.security.JwtUtil;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final JwtUtil jwtUtil;

    // 토큰 재발급
    @PostMapping("/refresh")
    public ResponseEntity<AccessTokenResponse> refresh(@CookieValue("refreshToken") String refreshToken,
            HttpServletResponse response) {
        if (refreshToken == null || refreshToken.isEmpty()) {
            throw new TokenException("Refresh token is missing");
        }

        AuthTokenResponse authTokenResponse = authService.refresh(refreshToken);

        setCookie(response, "refreshToken", authTokenResponse.getRefreshToken());
        return ResponseEntity.ok(AccessTokenResponse.builder()
                .accessToken(authTokenResponse.getAccessToken())
                .build());
    }

    // 토큰 검증
    @PostMapping("/validate")
    public ResponseEntity<Boolean> validate(@CookieValue("accessToken") String accessToken) {
        if (accessToken == null || accessToken.isEmpty()) {
            throw new TokenException("Access token is missing");
        }
        return ResponseEntity.ok(authService.validate(accessToken));
    }

    private void setCookie(HttpServletResponse response, String name, String value) {
        long maxAgeSeconds = jwtUtil.getRefreshExpiration();

        ResponseCookie cookie = ResponseCookie.from(name, value)
                .path("/")
                .httpOnly(true)
                .secure(true)
                .sameSite("None")
                .maxAge(maxAgeSeconds)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
