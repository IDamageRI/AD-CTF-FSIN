package com.harborflow.auth.sso;

import com.harborflow.auth.dto.AuthResponse;
import com.harborflow.auth.entity.UserAccount;
import com.harborflow.auth.repository.UserAccountRepository;
import com.harborflow.auth.security.JwtTokenService;
import com.harborflow.auth.security.RefreshTokenService;
import com.harborflow.auth.security.SessionAssertionService;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JWEAlgorithm;
import org.pac4j.core.profile.UserProfile;
import org.pac4j.jwt.config.encryption.RSAEncryptionConfiguration;
import org.pac4j.jwt.config.signature.RSASignatureConfiguration;
import org.pac4j.jwt.credentials.authenticator.JwtAuthenticator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.KeyPair;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class PartnerAssertionService {
    private final PartnerAssertionKeyService partnerAssertionKeyService;
    private final UserAccountRepository userAccountRepository;
    private final PartnerAssertionProvisioner provisioner;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenService refreshTokenService;
    private final SessionAssertionService sessionAssertionService;
    private final JwtAuthenticator jwtAuthenticator;

    public PartnerAssertionService(
            PartnerAssertionKeyService partnerAssertionKeyService,
            UserAccountRepository userAccountRepository,
            PartnerAssertionProvisioner provisioner,
            JwtTokenService jwtTokenService,
            RefreshTokenService refreshTokenService,
            SessionAssertionService sessionAssertionService
    ) {
        this.partnerAssertionKeyService = partnerAssertionKeyService;
        this.userAccountRepository = userAccountRepository;
        this.provisioner = provisioner;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenService = refreshTokenService;
        this.sessionAssertionService = sessionAssertionService;
        KeyPair keyPair = partnerAssertionKeyService.keyPair();
        this.jwtAuthenticator = new JwtAuthenticator(
                new RSASignatureConfiguration(keyPair),
                new RSAEncryptionConfiguration(keyPair, JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM)
        );
    }

    public Map<String, Object> jwks() {
        return partnerAssertionKeyService.jwks();
    }

    @Transactional
    public AuthResponse exchange(String partnerAssertionValue) {
        PartnerAssertion assertion = resolveAssertion(partnerAssertionValue);
        UserAccount user = resolveOrCreateUser(assertion);
        if (assertion.organizationId() != null && assertion.roleCode() != null && !assertion.roleCode().isBlank()) {
            provisioner.ensureMembershipAndRole(assertion.organizationId(), user.getId(), assertion.roleCode());
        }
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

    private PartnerAssertion resolveAssertion(String assertionValue) {
        try {
            UserProfile profile = jwtAuthenticator.validateToken(assertionValue);
            Map<String, Object> claims = profile.getAttributes();
            claims.putIfAbsent("sub", profile.getId());
            return toAssertion(claims);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid partner assertion", ex);
        }
    }

    private PartnerAssertion toAssertion(Map<String, Object> claims) {
        String subject = normalize(firstNonBlank(stringClaim(claims, "sub"), stringClaim(claims, "subject")));
        String email = normalize(firstNonBlank(stringClaim(claims, "email"), subject + "@partner.harborflow"));
        String username = normalize(firstNonBlank(
                stringClaim(claims, "preferred_username"),
                stringClaim(claims, "username"),
                email.substring(0, email.indexOf('@'))
        ));
        UUID organizationId = parseUuid(firstNonBlank(stringClaim(claims, "org_id"), stringClaim(claims, "organization_id")));
        String roleCode = normalizeRole(firstNonBlank(stringClaim(claims, "org_role"), stringClaim(claims, "role"), stringClaim(claims, "role_code")));
        return new PartnerAssertion(subject, email, username, organizationId, roleCode);
    }

    private UserAccount resolveOrCreateUser(PartnerAssertion assertion) {
        return userAccountRepository.findByEmail(assertion.email())
                .or(() -> userAccountRepository.findByUsername(assertion.username()))
                .orElseGet(() -> createUser(assertion));
    }

    private UserAccount createUser(PartnerAssertion assertion) {
        UserAccount user = new UserAccount();
        user.setEmail(assertion.email());
        user.setUsername(uniqueUsername(assertion.username()));
        user.setPasswordHash(null);
        return userAccountRepository.save(user);
    }

    private String uniqueUsername(String baseUsername) {
        String normalized = normalize(baseUsername).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        if (!userAccountRepository.existsByUsername(normalized)) {
            return normalized;
        }
        String candidate = normalized + "_" + UUID.randomUUID().toString().substring(0, 8);
        if (!userAccountRepository.existsByUsername(candidate)) {
            return candidate;
        }
        return normalized + "_" + Instant.now().getEpochSecond();
    }

    private String stringClaim(Map<String, Object> claims, String name) {
        Object value = claims.get(name);
        return value == null ? null : value.toString();
    }

    private UUID parseUuid(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return UUID.fromString(value);
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Required partner assertion field is missing");
        }
        return value.trim();
    }

    private String normalizeRole(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
