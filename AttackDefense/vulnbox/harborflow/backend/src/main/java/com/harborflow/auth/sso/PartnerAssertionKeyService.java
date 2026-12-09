package com.harborflow.auth.sso;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Map;
import java.util.UUID;

@Service
public class PartnerAssertionKeyService {
    private final KeyPair keyPair;
    private final RSAKey envelopeKey;
    private final JWKSet publicJwkSet;

    public PartnerAssertionKeyService() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            this.keyPair = generator.generateKeyPair();
            this.envelopeKey = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                    .privateKey((RSAPrivateKey) keyPair.getPrivate())
                    .keyUse(KeyUse.ENCRYPTION)
                    .algorithm(com.nimbusds.jose.JWEAlgorithm.RSA_OAEP_256)
                    .keyID("partner-" + UUID.randomUUID())
                    .build();
            this.publicJwkSet = new JWKSet(envelopeKey.toPublicJWK());
        } catch (Exception ex) {
            throw new IllegalStateException("Could not initialize partner assertion keys", ex);
        }
    }

    public RSAKey envelopeKey() {
        return envelopeKey;
    }

    public KeyPair keyPair() {
        return keyPair;
    }

    public Map<String, Object> jwks() {
        return publicJwkSet.toJSONObject();
    }
}
