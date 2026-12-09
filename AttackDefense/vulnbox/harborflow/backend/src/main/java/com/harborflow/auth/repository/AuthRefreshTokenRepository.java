package com.harborflow.auth.repository;

import com.harborflow.auth.entity.AuthRefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuthRefreshTokenRepository extends JpaRepository<AuthRefreshToken, UUID> {
    Optional<AuthRefreshToken> findByToken(String token);

    List<AuthRefreshToken> findByFamilyId(UUID familyId);
}
