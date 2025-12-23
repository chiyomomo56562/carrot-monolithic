package com.carrot.app.domain.user.dto;

import com.carrot.app.domain.user.entity.User;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserSignUpResponse {
    private Long id;
    private String email;
    private String nickname;

    public static UserSignUpResponse from(User user) {
        return UserSignUpResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .nickname(user.getNickname())
                .build();
    }
}
