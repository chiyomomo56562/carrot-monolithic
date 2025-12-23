package com.carrot.app.domain.user.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.carrot.app.domain.user.dto.UserSignUpRequest;
import com.carrot.app.domain.user.dto.UserSignUpResponse;
import com.carrot.app.domain.user.service.UserAuthService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserAuthController {
    private final UserAuthService userAuthService;

    // 회원가입
    @PostMapping(value = "/signup", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UserSignUpResponse> signup(
            @RequestPart("request") @Valid UserSignUpRequest userSignUpRequest,
            @RequestPart(value = "profileImage", required = false) MultipartFile profileImage) {
        UserSignUpResponse response = userAuthService.signup(userSignUpRequest, profileImage);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // 이메일 중복 확인
    @GetMapping("/email-exists")
    public ResponseEntity<Boolean> checkEmail(@RequestParam String email) {
        Boolean isDuplicate = userAuthService.checkEmailDuplicate(email);

        return ResponseEntity.ok(isDuplicate);
    }

    // 닉네임 중복 체크 누락
    @GetMapping("/nickname-exists")
    public ResponseEntity<Boolean> checkNickname(@RequestParam String nickname) {
        Boolean isDuplicate = userAuthService.checkNicknameDuplicate(nickname);

        return ResponseEntity.ok(isDuplicate);
    }

    // 이메일 인증
    @GetMapping("/email-verify")
    public ResponseEntity<String> verifyEmail(@RequestParam String token) {
        userAuthService.verifyEmail(token);
        return ResponseEntity.ok("Email verified successfully");
    }
}
