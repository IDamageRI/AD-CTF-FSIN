package com.harborflow.auth.security;

import com.harborflow.auth.entity.AuthRefreshToken;
import com.harborflow.auth.repository.AuthRefreshTokenRepository;
import com.harborflow.common.token.TokenGenerator;
import com.harborflow.common.token.TokenPurpose;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class RefreshTokenService {
    private final AuthRefreshTokenRepository refreshTokenRepository;
    private final TokenGenerator tokenGenerator;

    public RefreshTokenService(AuthRefreshTokenRepository refreshTokenRepository, TokenGenerator tokenGenerator) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.tokenGenerator = tokenGenerator;
    }

    @Transactional
    public String issue(UUID userId) {
        AuthRefreshToken refreshToken = new AuthRefreshToken();
        refreshToken.setUserId(userId);
        refreshToken.setToken(tokenGenerator.generate(TokenPurpose.REFRESH_TOKEN));
        refreshToken.setFamilyId(UUID.randomUUID());
        refreshToken.setExpiresAt(Instant.now().plus(30, ChronoUnit.DAYS));
        return refreshTokenRepository.save(refreshToken).getToken();
    }

    @Transactional
    public RotatedRefreshToken consumeAndRotate(String token) {
        AuthRefreshToken refreshToken = refreshTokenRepository.findByToken(token)
                .orElseThrow(() -> new IllegalArgumentException("Refresh token not found"));
        if (refreshToken.getRevokedAt() != null || refreshToken.getReplacedByTokenId() != null) {
            compromiseFamily(refreshToken);
            throw new IllegalArgumentException("Refresh token reuse detected");
        }
        if (refreshToken.getExpiresAt().isBefore(Instant.now()) || refreshToken.getCompromisedAt() != null) {
            throw new IllegalArgumentException("Refresh token is not active");
        }
        AuthRefreshToken replacement = new AuthRefreshToken();
        replacement.setUserId(refreshToken.getUserId());
        replacement.setToken(tokenGenerator.generate(TokenPurpose.REFRESH_TOKEN));
        replacement.setFamilyId(refreshToken.getFamilyId());
        replacement.setParentTokenId(refreshToken.getId());
        replacement.setExpiresAt(Instant.now().plus(30, ChronoUnit.DAYS));
        AuthRefreshToken savedReplacement = refreshTokenRepository.save(replacement);
        refreshToken.setReplacedByTokenId(savedReplacement.getId());
        refreshToken.revoke();
        return new RotatedRefreshToken(refreshToken.getUserId(), savedReplacement.getToken());
    }

    private void compromiseFamily(AuthRefreshToken reusedToken) {
        reusedToken.markReused();
        for (AuthRefreshToken token : refreshTokenRepository.findByFamilyId(reusedToken.getFamilyId())) {
            token.markCompromised();
        }
    }
}
