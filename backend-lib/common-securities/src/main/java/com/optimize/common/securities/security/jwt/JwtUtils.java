package com.optimize.common.securities.security.jwt;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import com.optimize.common.securities.security.services.UserDetailsImpl;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

@Component
public class JwtUtils {
  private static final Logger logger = LoggerFactory.getLogger(JwtUtils.class);

  static final int HS256_MIN_BYTES = 32;
  static final int HS384_MIN_BYTES = 48;
  static final int HS512_MIN_BYTES = 64;

  @Value("${bezkoder.app.jwtSecret}")
  private String jwtSecret;

  @Value("${bezkoder.app.jwtExpirationMs}")
  private int jwtExpirationMs;

  private Key signingKey;
  private SignatureAlgorithm algorithm;

  @PostConstruct
  public void initSigningKey() {
    byte[] keyBytes = decodeSecret(jwtSecret);
    this.algorithm = algorithmFor(keyBytes.length);
    this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    logger.info(
        "Signature des jetons de session : {} (clé de {} bits). HS512 demande au moins {} octets. "
            + "Le secret actuel reste utilisable : changer JWT_SECRET déconnecte les sessions déjà ouvertes.",
        algorithm.getValue(), keyBytes.length * 8, HS512_MIN_BYTES);
  }

  public String generateJwtToken(Authentication authentication) {
    UserDetailsImpl userPrincipal = (UserDetailsImpl) authentication.getPrincipal();
    return generateJwtToken(userPrincipal);
  }

  public String generateJwtToken(UserDetailsImpl userPrincipal) {
    return sign(Jwts.builder()
        .setSubject(userPrincipal.getUsername())
        .claim("authorities", userPrincipal.getAuthorities()));
  }

  public String generateTokenFromUsername(String username) {
    return sign(Jwts.builder().setSubject(username));
  }

  private String sign(JwtBuilder builder) {
    if (signingKey == null || algorithm == null) {
      throw new IllegalStateException(missingKeyMessage());
    }
    return builder
        .setIssuedAt(new Date())
        .setExpiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
        .signWith(signingKey, algorithm)
        .compact();
  }

  private Key key() {
    if (signingKey == null) {
      throw new IllegalStateException(missingKeyMessage());
    }
    return signingKey;
  }

  public String getUserNameFromJwtToken(String token) {
    return Jwts.parserBuilder().setSigningKey(key()).build()
        .parseClaimsJws(token).getBody().getSubject();
  }

  public boolean validateJwtToken(String authToken) {
    try {
      Jwts.parserBuilder().setSigningKey(key()).build().parseClaimsJws(authToken);
      return true;
    } catch (io.jsonwebtoken.MalformedJwtException e) {
      logger.error("Invalid JWT token: {}", e.getMessage());
    } catch (io.jsonwebtoken.ExpiredJwtException e) {
      logger.error("JWT token is expired: {}", e.getMessage());
    } catch (io.jsonwebtoken.UnsupportedJwtException e) {
      logger.error("JWT token is unsupported: {}", e.getMessage());
    } catch (IllegalArgumentException e) {
      logger.error("JWT claims string is empty: {}", e.getMessage());
    }

    return false;
  }

  /**
   * Base64 d'abord (c'est ainsi que {@code openssl rand -base64} produit JWT_SECRET),
   * puis les octets UTF-8 si la valeur n'est pas un Base64 d'au moins 32 octets.
   */
  static byte[] decodeSecret(String secret) {
    if (secret == null || secret.isBlank()) {
      throw new IllegalStateException(missingKeyMessage());
    }
    String trimmed = secret.trim();
    try {
      byte[] decoded = Decoders.BASE64.decode(trimmed);
      if (decoded.length >= HS256_MIN_BYTES) {
        return decoded;
      }
    } catch (RuntimeException ignored) {
      // Valeur littérale, pas un Base64.
    }
    byte[] raw = trimmed.getBytes(StandardCharsets.UTF_8);
    if (raw.length >= HS256_MIN_BYTES) {
      return raw;
    }
    throw new IllegalStateException(tooShortMessage(Math.max(raw.length, 0)));
  }

  static SignatureAlgorithm algorithmFor(int keyBytes) {
    if (keyBytes >= HS512_MIN_BYTES) {
      return SignatureAlgorithm.HS512;
    }
    if (keyBytes >= HS384_MIN_BYTES) {
      return SignatureAlgorithm.HS384;
    }
    if (keyBytes >= HS256_MIN_BYTES) {
      return SignatureAlgorithm.HS256;
    }
    throw new IllegalStateException(tooShortMessage(keyBytes));
  }

  private static String missingKeyMessage() {
    return "JWT_SECRET est absent. Posez une clé d'au moins 32 octets "
        + "(openssl rand -base64 64 pour HS512) dans la variable d'environnement JWT_SECRET.";
  }

  private static String tooShortMessage(int keyBytes) {
    return "JWT_SECRET est trop court pour signer une session : " + (keyBytes * 8)
        + " bits. Il faut au moins 256 bits (32 octets) pour HS256, 384 bits (48 octets) pour HS384, "
        + "512 bits (64 octets) pour HS512. Générer : openssl rand -base64 64. "
        + "Remplacer le secret d'un environnement déjà en service déconnecte les sessions ouvertes.";
  }
}
