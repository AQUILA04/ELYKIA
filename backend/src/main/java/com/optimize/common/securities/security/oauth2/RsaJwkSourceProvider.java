package com.optimize.common.securities.security.oauth2;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Construit la {@link JWKSource} RSA du serveur d'autorisation embarqué, avec support natif
 * de la rotation sans coupure (clé privée primaire + clé publique précédente publiées conjointement
 * dans {@code /oauth2/jwks}).
 */
public final class RsaJwkSourceProvider {

    private static final Logger log = LoggerFactory.getLogger(RsaJwkSourceProvider.class);

    private RsaJwkSourceProvider() {
    }

    public static JWKSource<SecurityContext> create(SecurityAuthProperties.EmbeddedProperties embedded) {
        List<JWK> keys = new ArrayList<>();
        String primaryKid = StringUtils.hasText(embedded.getJwkKeyId())
                ? embedded.getJwkKeyId().trim()
                : "elykia-rsa-" + UUID.randomUUID();

        RSAKey primaryKey;
        if (StringUtils.hasText(embedded.getJwkPrivateKeyPem())) {
            primaryKey = loadPrimaryRsaKey(embedded.getJwkPrivateKeyPem(), primaryKid);
            log.info("Loaded persistent RSA signing key for embedded OAuth2 server (kid={})", primaryKid);
        } else {
            primaryKey = generateEphemeralRsaKey(primaryKid);
            log.warn("No SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM configured: generated ephemeral RSA-2048 key (kid={}). Non-prod only!", primaryKid);
        }
        keys.add(primaryKey);

        if (StringUtils.hasText(embedded.getJwkPreviousPublicKeyPem())) {
            String prevKid = StringUtils.hasText(embedded.getJwkPreviousKeyId())
                    ? embedded.getJwkPreviousKeyId().trim()
                    : "elykia-rsa-previous";
            RSAKey previousPublic = loadPublicRsaKey(embedded.getJwkPreviousPublicKeyPem(), prevKid);
            keys.add(previousPublic);
            log.info("Loaded previous RSA public key for zero-downtime key rotation (kid={})", prevKid);
        }

        return new ImmutableJWKSet<>(new JWKSet(keys));
    }

    static RSAKey loadPrimaryRsaKey(String pemOrBase64, String keyId) {
        try {
            byte[] der = decodePem(pemOrBase64, "PRIVATE KEY");
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            RSAPrivateKey privateKey = (RSAPrivateKey) keyFactory.generatePrivate(new PKCS8EncodedKeySpec(der));
            if (!(privateKey instanceof RSAPrivateCrtKey crtKey)) {
                throw new IllegalStateException("La clé privée RSA doit être au format PKCS#8 CRT pour dériver la clé publique.");
            }
            RSAPublicKeySpec publicKeySpec = new RSAPublicKeySpec(crtKey.getModulus(), crtKey.getPublicExponent());
            RSAPublicKey publicKey = (RSAPublicKey) keyFactory.generatePublic(publicKeySpec);
            return new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyID(keyId)
                    .build();
        } catch (Exception ex) {
            throw new IllegalStateException("Impossible de charger SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM: " + ex.getMessage(), ex);
        }
    }

    static RSAKey loadPublicRsaKey(String pemOrBase64, String keyId) {
        try {
            byte[] der = decodePem(pemOrBase64, "PUBLIC KEY");
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            RSAPublicKey publicKey = (RSAPublicKey) keyFactory.generatePublic(new X509EncodedKeySpec(der));
            return new RSAKey.Builder(publicKey)
                    .keyID(keyId)
                    .build();
        } catch (Exception ex) {
            throw new IllegalStateException("Impossible de charger SECURITY_OAUTH2_JWK_PREVIOUS_PUBLIC_KEY_PEM: " + ex.getMessage(), ex);
        }
    }

    private static RSAKey generateEphemeralRsaKey(String keyId) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey((RSAPrivateKey) pair.getPrivate())
                    .keyID(keyId)
                    .build();
        } catch (Exception ex) {
            throw new IllegalStateException("Erreur lors de la génération de la paire RSA éphémère", ex);
        }
    }

    private static byte[] decodePem(String raw, String pemType) {
        String normalized = raw.trim().replace("\\n", "\n");
        // Si la valeur entière a été encodée en Base64 dans une variable d'environnement
        if (!normalized.contains("-----BEGIN")) {
            byte[] firstDecode = Base64.getMimeDecoder().decode(normalized);
            String asText = new String(firstDecode, StandardCharsets.UTF_8);
            if (asText.contains("-----BEGIN")) {
                normalized = asText;
            } else {
                return firstDecode;
            }
        }
        String stripped = normalized
                .replace("-----BEGIN " + pemType + "-----", "")
                .replace("-----END " + pemType + "-----", "")
                .replaceAll("\\s+", "");
        return Base64.getDecoder().decode(stripped);
    }
}
