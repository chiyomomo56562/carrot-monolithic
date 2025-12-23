package com.carrot.app.domain.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.carrot.app.domain.user.dto.UserSignUpRequest;
import com.carrot.app.domain.user.dto.UserSignUpResponse;
import com.carrot.app.domain.user.repository.UserRepository;
import com.carrot.app.domain.user.service.UserAuthService;
import com.carrot.app.global.config.SecurityConfig;
import com.carrot.app.global.security.JwtUtil;
import com.carrot.app.global.security.LoginSuccessHandler;
import com.carrot.app.global.security.CustomLogoutHandler;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@WebMvcTest(UserAuthController.class)
@Import(SecurityConfig.class)
class UserAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private UserAuthService userAuthService;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private LoginSuccessHandler loginSuccessHandler;

    @MockBean
    private CustomLogoutHandler customLogoutHandler;

    @MockBean
    private UserRepository userRepository;

    @Test
    @DisplayName("회원가입 성공 - 프로필 이미지 없이")
    void signup_Success() throws Exception {
        // given
        UserSignUpRequest request = UserSignUpRequest.builder()
                .email("test@example.com")
                .password("Password123!")
                .nickname("tester")
                .location("Seoul")
                .build();

        UserSignUpResponse response = UserSignUpResponse.builder()
                .email("test@example.com")
                .nickname("tester")
                .build();

        when(userAuthService.signup(any(UserSignUpRequest.class), eq(null))).thenReturn(response);

        MockMultipartFile requestPart = new MockMultipartFile(
                "request",
                "",
                MediaType.APPLICATION_JSON_VALUE,
                objectMapper.writeValueAsBytes(request));

        // when & then
        mockMvc.perform(multipart("/api/users/signup")
                .file(requestPart)
                .with(csrf())
                .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("test@example.com"))
                .andExpect(jsonPath("$.nickname").value("tester"));
    }

    @Test
    @DisplayName("회원가입 실패 - 유효하지 않은 이메일")
    void signup_Fail_InvalidEmail() throws Exception {
        // given
        UserSignUpRequest request = UserSignUpRequest.builder()
                .email("invalid-email")
                .password("Password123!")
                .nickname("tester")
                .location("Seoul")
                .build();

        MockMultipartFile requestPart = new MockMultipartFile(
                "request",
                "",
                MediaType.APPLICATION_JSON_VALUE,
                objectMapper.writeValueAsBytes(request));

        // when & then
        mockMvc.perform(multipart("/api/users/signup")
                .file(requestPart)
                .with(csrf())
                .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.email").exists());
    }

    @Test
    @DisplayName("이메일 중복 확인 성공")
    void checkEmail_Success() throws Exception {
        // given
        String email = "test@example.com";
        when(userAuthService.checkEmailDuplicate(email)).thenReturn(true);

        // when & then
        mockMvc.perform(get("/api/users/email-exists")
                .param("email", email))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));
    }

    @Test
    @DisplayName("닉네임 중복 확인 성공")
    void checkNickname_Success() throws Exception {
        // given
        String nickname = "tester";
        when(userAuthService.checkNicknameDuplicate(nickname)).thenReturn(false);

        // when & then
        mockMvc.perform(get("/api/users/nickname-exists")
                .param("nickname", nickname))
                .andExpect(status().isOk())
                .andExpect(content().string("false"));
    }

    @Test
    @DisplayName("이메일 인증 성공")
    void verifyEmail_Success() throws Exception {
        // given
        String token = "valid-token";

        // when & then
        mockMvc.perform(get("/api/users/email-verify")
                .param("token", token))
                .andExpect(status().isOk())
                .andExpect(content().string("Email verified successfully"));
    }
}
