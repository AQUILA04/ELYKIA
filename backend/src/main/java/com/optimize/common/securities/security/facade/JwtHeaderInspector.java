package com.optimize.common.securities.security.facade;

import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Inspecteur léger de l'en-tête JOSE (segment 0 d'un JWS compact) pour prévenir
 * les attaques par confusion d'algorithme (alg=none, HS256 présenté contre une clé RSA, etc.)
 * et router de manière déterministe en mode HYBRID.
 * <p>
 * Ne fait jamais confiance au payload : seule la stratégie dédiée valide la signature.
 */
public final class JwtHeaderInspector {

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();
    private static final Set<String> SYMMETRIC_ALGS = Set.of("HS256", "HS384", "HS512");
    private static final Set<String> ASYMMETRIC_ALGS = Set.of(
            "RS256", "RS384", "RS512",
            "ES256", "ES384", "ES512",
            "PS256", "PS384", "PS512",
            "EdDSA"
    );

    private JwtHeaderInspector() {
    }

    public record JwtHeaderHint(String algorithm, String keyId, String type) {
        public boolean isNoneAlgorithm() {
            return algorithm == null || "NONE".equals(algorithm.toUpperCase(Locale.ROOT));
        }

        public boolean isSymmetricHmac() {
            return algorithm != null && SYMMETRIC_ALGS.contains(algorithm);
        }

        public boolean isAsymmetric() {
            return algorithm != null && ASYMMETRIC_ALGS.contains(algorithm);
        }
    }

    public static Optional<JwtHeaderHint> inspect(String rawToken) {
        if (!StringUtils.hasText(rawToken)) {
            return Optional.empty();
        }
        String[] parts = rawToken.split("\\.");
        if (parts.length != 3 || !StringUtils.hasText(parts[0]) || !StringUtils.hasText(parts[2])) {
            return Optional.empty();
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(parts[0]);
            JsonNode header = MAPPER.readTree(new String(decoded, StandardCharsets.UTF_8));
            if (header == null || !header.isObject()) {
                return Optional.empty();
            }
            String alg = textOrNull(header, "alg");
            String kid = textOrNull(header, "kid");
            String typ = textOrNull(header, "typ");
            if (!StringUtils.hasText(alg) || "NONE".equalsIgnoreCase(alg)) {
                return Optional.empty();
            }
            return Optional.of(new JwtHeaderHint(alg, kid, typ));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode child = node.get(field);
        return (child != null && child.isTextual()) ? child.asText() : null;
    }
}
