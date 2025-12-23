package com.carrot.app.domain.auth.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

import com.carrot.app.domain.auth.document.RefreshToken;

public interface RefreshTokenRepository extends CrudRepository<RefreshToken, String> {
    Optional<RefreshToken> findByRefreshToken(String refreshToken);

    List<RefreshToken> findAllByUserId(Long userId);

    void deleteByRefreshToken(String refreshToken);
}
