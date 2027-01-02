package com.optimize.common.securities.security.jwt;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import javax.crypto.SecretKey;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import com.optimize.common.securities.security.services.UserDetailsImpl;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.MacAlgorithm;
import io.jsonwebtoken.security.SecurityException;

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

  private SecretKey signingKey;
  private MacAlgorithm algorithm;

  @PostConstruct
  public void initSigningKey() {
    byte[] keyBytes = decodeSecret(jwtSecret);
    this.algorithm = algorithmFor(keyBytes.length);
    this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    logger.info(
        "Signature des jetons de session : {} (clé de {} bits).",
        algorithm.getId(), keyBytes.length * 8);
  }

  public String generateJwtToken(Authentication authentication) {
    UserDetailsImpl userPrincipal = (UserDetailsImpl) authentication.getPrincipal();
    return generateJwtToken(userPrincipal);
  }

  public String generateJwtToken(UserDetailsImpl userPrincipal) {
    return sign(Jwts.builder()
            .subject(userPrincipal.getUsername())
            // Les droits en simples chaînes : en objets, le jeton d'un profil complet dépasse 8 Ko.
            .claim("authorities", userPrincipal.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList())
            .claim("agencyId", userPrincipal.getAgencyId()));
  }

  public String generateTokenFromUsername(String username) {
    return sign(Jwts.builder().subject(username));
  }

  private String sign(JwtBuilder builder) {
    ensureReady();
    return builder
            .issuedAt(new Date())
            .expiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
            .signWith(signingKey, algorithm)
            .compact();
  }

  public Long getAgencyIdFromJwtToken(String token) {
    Object raw = Jwts.parser()
            .verifyWith(key())
            .build()
            .parseSignedClaims(token)
            .getPayload()
            .get("agencyId");
    if (raw == null) {
      return null;
    }
    return Long.valueOf(raw.toString());
  }

  private SecretKey key() {
    ensureReady();
    return signingKey;
  }

  private void ensureReady() {
    if (signingKey == null || algorithm == null) {
      initSigningKey();
    }
  }

  public String getUserNameFromJwtToken(String token) {
    return Jwts.parser()
               .verifyWith(key())
               .build()
               .parseSignedClaims(token)
               .getPayload()
               .getSubject();
  }

  public boolean validateJwtToken(String authToken) {
    try {
      Jwts.parser().verifyWith(key()).build().parseSignedClaims(authToken);
      return true;
    } catch (SecurityException | MalformedJwtException e) {
      logger.error("Invalid JWT token: {}", e.getMessage());
    } catch (ExpiredJwtException e) {
      logger.error("JWT token is expired: {}", e.getMessage());
    } catch (UnsupportedJwtException e) {
      logger.error("JWT token is unsupported: {}", e.getMessage());
    } catch (IllegalArgumentException e) {
      logger.error("JWT claims string is empty: {}", e.getMessage());
    }

    return false;
  }

  public java.time.Instant getExpirationFromJwtToken(String token) {
    Date exp = Jwts.parser()
            .verifyWith(key())
            .build()
            .parseSignedClaims(token)
            .getPayload()
            .getExpiration();
    return exp != null ? exp.toInstant() : null;
  }

  public int getJwtExpirationMs() {
    return jwtExpirationMs;
  }

  MacAlgorithm currentAlgorithm() {
    ensureReady();
    return algorithm;
  }

  static byte[] decodeSecret(String secret) {
    if (secret == null || secret.isBlank()) {
      throw new IllegalStateException("JWT_SECRET est absent.");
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
    throw new IllegalStateException("JWT_SECRET est trop court pour signer une session.");
  }

  static MacAlgorithm algorithmFor(int keyBytes) {
    if (keyBytes >= HS512_MIN_BYTES) {
      return Jwts.SIG.HS512;
    }
    if (keyBytes >= HS384_MIN_BYTES) {
      return Jwts.SIG.HS384;
    }
    if (keyBytes >= HS256_MIN_BYTES) {
      return Jwts.SIG.HS256;
    }
    throw new IllegalStateException("JWT_SECRET est trop court pour signer une session.");
  }
}
