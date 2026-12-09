package com.harborflow.auth.service;

import com.harborflow.auth.dto.AuthResponse;
import com.harborflow.auth.dto.CurrentUserResponse;
import com.harborflow.auth.dto.LoginRequest;
import com.harborflow.auth.dto.RefreshTokenRequest;
import com.harborflow.auth.dto.RegisterRequest;
import com.harborflow.auth.entity.UserAccount;
import com.harborflow.auth.repository.UserAccountRepository;
import com.harborflow.auth.security.JwtTokenService;
import com.harborflow.auth.security.RefreshTokenService;
import com.harborflow.auth.security.SessionAssertionService;
import com.harborflow.authorization.PermissionService;
import com.harborflow.common.exception.ForbiddenOperationException;
import com.harborflow.common.exception.ResourceNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuthService {
    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenService refreshTokenService;
    private final SessionAssertionService sessionAssertionService;
    private final PermissionService permissionService;

    public AuthService(UserAccountRepository userAccountRepository, PasswordEncoder passwordEncoder, JwtTokenService jwtTokenService, RefreshTokenService refreshTokenService, SessionAssertionService sessionAssertionService, PermissionService permissionService) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenService = refreshTokenService;
        this.sessionAssertionService = sessionAssertionService;
        this.permissionService = permissionService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        UserAccount invited = userAccountRepository.findByEmail(request.email()).orElse(null);
        if (invited != null) {
            if (invited.getPasswordHash() != null) {
                throw new IllegalArgumentException("Email is already registered");
            }
            if (!invited.getUsername().equals(request.username()) && userAccountRepository.existsByUsername(request.username())) {
                throw new IllegalArgumentException("Username is already registered");
            }
            invited.setUsername(request.username());
            invited.setPasswordHash(passwordEncoder.encode(request.password()));
            return tokenResponse(userAccountRepository.save(invited));
        }
        if (userAccountRepository.existsByUsername(request.username())) {
            throw new IllegalArgumentException("Username is already registered");
        }
        UserAccount user = new UserAccount();
        user.setEmail(request.email());
        user.setUsername(request.username());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        UserAccount saved = userAccountRepository.save(user);
        return tokenResponse(saved);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        UserAccount user = userAccountRepository.findByEmail(request.usernameOrEmail())
                .or(() -> userAccountRepository.findByUsername(request.usernameOrEmail()))
                .orElseThrow(() -> new ForbiddenOperationException("Invalid credentials"));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ForbiddenOperationException("Invalid credentials");
        }
        return tokenResponse(user);
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse me() {
        UUID userId = permissionService.currentUserId();
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Current user not found"));
        return new CurrentUserResponse(user.getId(), user.getEmail(), user.getUsername());
    }

    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        String rawRefreshToken = sessionAssertionService.resolveRefreshToken(request.refreshToken());
        var rotated = refreshTokenService.consumeAndRotate(rawRefreshToken);
        UserAccount user = userAccountRepository.findById(rotated.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Refresh token user not found"));
        String token = jwtTokenService.issue(user.getId(), user.getEmail(), user.getUsername());
        return new AuthResponse(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                "Bearer",
                token,
                sessionAssertionService.issueRefreshAssertion(rotated.refreshToken()),
                jwtTokenService.expiresAt()
        );
    }

    private AuthResponse tokenResponse(UserAccount user) {
        String token = jwtTokenService.issue(user.getId(), user.getEmail(), user.getUsername());
        String refreshToken = refreshTokenService.issue(user.getId());
        return new AuthResponse(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                "Bearer",
                token,
                sessionAssertionService.issueRefreshAssertion(refreshToken),
                jwtTokenService.expiresAt()
        );
    }
}
