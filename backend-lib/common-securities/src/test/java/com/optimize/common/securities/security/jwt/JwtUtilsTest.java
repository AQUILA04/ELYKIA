package com.optimize.common.securities.security.jwt;

import com.optimize.common.securities.security.services.UserDetailsImpl;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtUtilsTest {

    @Test
    void refreshSignsWithTheSameKeyWhenTheSecretIs384Bits() {
        JwtUtils utils = utilsWith(Base64.getEncoder().encodeToString(new byte[48]));

        String fromLogin = utils.generateJwtToken(authentication());
        String fromRefresh = utils.generateTokenFromUsername("ada");

        assertEquals("HS384", algorithmOf(fromLogin));
        assertEquals("HS384", algorithmOf(fromRefresh));
        assertTrue(utils.validateJwtToken(fromLogin));
        assertTrue(utils.validateJwtToken(fromRefresh));
        assertEquals("ada", utils.getUserNameFromJwtToken(fromRefresh));
    }

    @Test
    void usesHs512WhenTheSecretDecodesTo64Bytes() {
        JwtUtils utils = utilsWith(Base64.getEncoder().encodeToString(new byte[64]));

        String token = utils.generateTokenFromUsername("ada");

        assertEquals("HS512", algorithmOf(token));
        assertTrue(utils.validateJwtToken(token));
    }

    @Test
    void usesHs256WhenTheSecretDecodesTo32Bytes() {
        JwtUtils utils = utilsWith(Base64.getEncoder().encodeToString(new byte[32]));

        assertEquals("HS256", algorithmOf(utils.generateJwtToken(authentication())));
    }

    @Test
    void acceptsALiteralSecretLongEnoughForHmac() {
        String literal = "elykia-test-jwt-secret-must-remain-local-and-never-be-used-outside-tests-2026";
        JwtUtils utils = utilsWith(literal);

        String token = utils.generateTokenFromUsername("ada");

        assertTrue(utils.validateJwtToken(token));
        assertEquals(SignatureAlgorithm.HS512.getValue(), algorithmOf(token));
    }

    @Test
    void refusesAShortSecretAtStartup() {
        JwtUtils utils = new JwtUtils();
        ReflectionTestUtils.setField(utils, "jwtSecret", Base64.getEncoder().encodeToString(new byte[16]));
        ReflectionTestUtils.setField(utils, "jwtExpirationMs", 60_000);

        IllegalStateException ex = assertThrows(IllegalStateException.class, utils::initSigningKey);

        assertTrue(ex.getMessage().contains("JWT_SECRET"));
        assertTrue(ex.getMessage().contains("256"));
    }

    @Test
    void loginAndRefreshTokensShareTheSigningKey() {
        byte[] raw = new byte[48];
        java.util.Arrays.fill(raw, (byte) 7);
        assertEquals(48, raw.length);
        JwtUtils utils = utilsWith(Base64.getEncoder().encodeToString(raw));

        String access = utils.generateJwtToken(principal());
        assertTrue(utils.validateJwtToken(access));
        assertEquals("ada", Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(raw))
                .build()
                .parseClaimsJws(access)
                .getBody()
                .getSubject());
    }

    private static JwtUtils utilsWith(String secret) {
        JwtUtils utils = new JwtUtils();
        ReflectionTestUtils.setField(utils, "jwtSecret", secret);
        ReflectionTestUtils.setField(utils, "jwtExpirationMs", 60_000);
        utils.initSigningKey();
        return utils;
    }

    private static UsernamePasswordAuthenticationToken authentication() {
        return new UsernamePasswordAuthenticationToken(principal(), null, principal().getAuthorities());
    }

    private static UserDetailsImpl principal() {
        return new UserDetailsImpl(7L, "ada", "ada@example.test", "secret",
                List.of(new SimpleGrantedAuthority("ROLE_USER")), "COMMERCIAL");
    }

    private static String algorithmOf(String token) {
        String header = new String(Decoders.BASE64URL.decode(token.split("\\.")[0]), StandardCharsets.UTF_8);
        int alg = header.indexOf("\"alg\":\"");
        return header.substring(alg + 7, header.indexOf('"', alg + 7));
    }
}
