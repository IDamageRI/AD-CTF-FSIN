package com.harborflow.auth.security;

import com.harborflow.auth.sso.PartnerAssertionKeyService;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.crypto.RSAEncrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import org.pac4j.core.profile.UserProfile;
import org.pac4j.jwt.config.encryption.RSAEncryptionConfiguration;
import org.pac4j.jwt.config.signature.RSASignatureConfiguration;
import org.pac4j.jwt.credentials.authenticator.JwtAuthenticator;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;

@Service
public class SessionAssertionService {
    private static final String TOKEN_USE_REFRESH = "refresh";

    private final PartnerAssertionKeyService partnerAssertionKeyService;
    private final JwtAuthenticator jwtAuthenticator;

    public SessionAssertionService(PartnerAssertionKeyService partnerAssertionKeyService) {
        this.partnerAssertionKeyService = partnerAssertionKeyService;
        KeyPair keyPair = partnerAssertionKeyService.keyPair();
        this.jwtAuthenticator = new JwtAuthenticator(
                new RSASignatureConfiguration(keyPair),
                new RSAEncryptionConfiguration(keyPair, JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM)
        );
    }

    public String issueRefreshAssertion(String refreshToken) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claimsSet = new JWTClaimsSet.Builder()
                    .subject(TOKEN_USE_REFRESH)
                    .claim("token_use", TOKEN_USE_REFRESH)
                    .claim("grant_type", "refresh_token")
                    .claim("refresh_token", refreshToken)
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plus(30, ChronoUnit.DAYS)))
                    .build();
            EncryptedJWT jwt = new EncryptedJWT(
                    new JWEHeader.Builder(JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM)
                            .keyID(partnerAssertionKeyService.envelopeKey().getKeyID())
                            .build(),
                    claimsSet
            );
            jwt.encrypt(new RSAEncrypter(partnerAssertionKeyService.envelopeKey().toRSAPublicKey()));
            return jwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException("Could not issue refresh assertion", ex);
        }
    }

    public String resolveRefreshToken(String refreshTokenOrAssertion) {
        if (!looksLikeCompactJwe(refreshTokenOrAssertion)) {
            return refreshTokenOrAssertion;
        }
        try {
            UserProfile profile = jwtAuthenticator.validateToken(refreshTokenOrAssertion);
            Map<String, Object> claims = profile.getAttributes();
            String tokenUse = stringClaim(claims, "token_use");
            String grantType = stringClaim(claims, "grant_type");
            String refreshToken = stringClaim(claims, "refresh_token");
            if (!TOKEN_USE_REFRESH.equals(tokenUse) || !"refresh_token".equals(grantType) || refreshToken == null || refreshToken.isBlank()) {
                throw new IllegalArgumentException("Invalid refresh assertion");
            }
            return refreshToken;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid refresh assertion", ex);
        }
    }

    private boolean looksLikeCompactJwe(String value) {
        return value != null && value.chars().filter(ch -> ch == '.').count() == 4;
    }

    private String stringClaim(Map<String, Object> claims, String name) {
        Object value = claims.get(name);
        return value == null ? null : value.toString();
    }
}
