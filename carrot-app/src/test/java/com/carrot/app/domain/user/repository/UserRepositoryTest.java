package com.carrot.app.domain.user.repository;

import static org.assertj.core.api.Assertions.*;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.carrot.app.domain.user.entity.User;
import com.carrot.app.global.config.JpaConfig;

@DataJpaTest
@Import(JpaConfig.class)
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    @DisplayName("사용자 저장 및 이메일로 조회 성공")
    void findByEmail_Success() {
        // given
        User user = User.builder()
                .email("test@example.com")
                .password("password")
                .nickname("tester")
                .location("Seoul")
                .role(User.Role.ROLE_USER)
                .status(User.Status.ACTIVE)
                .build();
        userRepository.save(user);

        // when
        Optional<User> found = userRepository.findByEmail("test@example.com");

        // then
        assertThat(found).isPresent();
        assertThat(found.get().getEmail()).isEqualTo("test@example.com");
        assertThat(found.get().getNickname()).isEqualTo("tester");
    }

    @Test
    @DisplayName("존재하지 않는 이메일 조회시 빈 Optional 반환")
    void findByEmail_NotFound() {
        // when
        Optional<User> found = userRepository.findByEmail("nonexistent@example.com");

        // then
        assertThat(found).isEmpty();
    }

    @Test
    @DisplayName("닉네임으로 사용자 조회 성공")
    void findByNickname_Success() {
        // given
        User user = User.builder()
                .email("test2@example.com")
                .password("password")
                .nickname("uniqueNick")
                .location("Busan")
                .build();
        userRepository.save(user);

        // when
        Optional<User> found = userRepository.findByNickname("uniqueNick");

        // then
        assertThat(found).isPresent();
        assertThat(found.get().getNickname()).isEqualTo("uniqueNick");
    }

    @Test
    @DisplayName("이메일로 사용자 삭제 성공")
    void deleteByEmail_Success() {
        // given
        String email = "delete@example.com";
        User user = User.builder()
                .email(email)
                .password("password")
                .nickname("deleter")
                .location("Daegu")
                .build();
        userRepository.save(user);

        // when
        userRepository.deleteByEmail(email);
        userRepository.flush(); // deleteByEmail은 void이므로 flush를 통해 반영 확인 준비

        // then
        Optional<User> found = userRepository.findByEmail(email);
        assertThat(found).isEmpty();
    }

    @Test
    @DisplayName("JPA Auditing 기능 확인 (createdAt, updatedAt)")
    void jpaAuditing_Success() {
        // given
        User user = User.builder()
                .email("audit@example.com")
                .password("password")
                .nickname("auditor")
                .location("Incheon")
                .build();

        // when
        User savedUser = userRepository.save(user);

        // then
        assertThat(savedUser.getCreatedAt()).isNotNull();
        assertThat(savedUser.getUpdatedAt()).isNotNull();
        assertThat(savedUser.getCreatedAt()).isEqualTo(savedUser.getUpdatedAt());
    }
}
