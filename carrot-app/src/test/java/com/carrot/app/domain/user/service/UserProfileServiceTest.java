package com.carrot.app.domain.user.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.carrot.app.domain.user.dto.UserProfileResponse;
import com.carrot.app.domain.user.entity.User;
import com.carrot.app.domain.user.repository.UserRepository;
import com.carrot.app.global.exception.UserNotFoundException;

@ExtendWith(MockitoExtension.class)
class UserProfileServiceTest {

    @InjectMocks
    private UserProfileService userProfileService;

    @Mock
    private UserRepository userRepository;

    @Test
    @DisplayName("프로필 조회 성공")
    void getUserProfile_success() {
        // given
        String email = "test@example.com";
        User user = User.builder()
                .id(1L)
                .email(email)
                .nickname("testNick")
                .location("Seoul")
                .profileImageUrl("http://img.url")
                .build();

        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));

        // when
        UserProfileResponse response = userProfileService.getUserProfile(email);

        // then
        assertNotNull(response);
        assertEquals(user.getId(), response.getId());
        assertEquals(user.getNickname(), response.getNickname());
        assertEquals(user.getLocation(), response.getLocation());
        assertEquals(user.getProfileImageUrl(), response.getProfileImageUrl());
    }

    @Test
    @DisplayName("프로필 조회 실패 - 사용자 없음")
    void getUserProfile_fail_userNotFound() {
        // given
        String email = "notfound@example.com";
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        // when & then
        assertThrows(UserNotFoundException.class, () -> userProfileService.getUserProfile(email));
    }
}
