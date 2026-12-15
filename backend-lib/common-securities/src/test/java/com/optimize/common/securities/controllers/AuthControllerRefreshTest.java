package com.optimize.common.securities.controllers;

import com.optimize.common.securities.models.RefreshToken;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.payload.request.TokenRefreshRequest;
import com.optimize.common.securities.payload.response.TokenRefreshResponse;
import com.optimize.common.securities.security.jwt.JwtUtils;
import com.optimize.common.securities.security.jwt.advice.TokenControllerAdvice;
import com.optimize.common.securities.security.jwt.exception.TokenRefreshException;
import com.optimize.common.securities.security.services.RefreshTokenService;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.security.services.UserDetailsServiceImpl;
import com.optimize.common.securities.service.UserAuthorizedDeviceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.ServletWebRequest;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthControllerRefreshTest {

    private final RefreshTokenService refreshTokenService = mock(RefreshTokenService.class);
    private final UserDetailsServiceImpl userDetailsService = mock(UserDetailsServiceImpl.class);
    private final UserAuthorizedDeviceService deviceService = mock(UserAuthorizedDeviceService.class);
    private JwtUtils jwtUtils;
    private AuthController controller;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret", Base64.getEncoder().encodeToString(new byte[48]));
        ReflectionTestUtils.setField(jwtUtils, "jwtExpirationMs", 60_000);
        jwtUtils.initSigningKey();

        controller = new AuthController();
        controller.setJwtUtils(jwtUtils);
        controller.setRefreshTokenService(refreshTokenService);
        controller.setUserDetailsService(userDetailsService);
        controller.setUserAuthorizedDeviceService(deviceService);
    }

    @Test
    void refreshWithA384BitKeyReturnsAValidAccessTokenAndANewRefreshToken() {
        RefreshToken current = stored("old-refresh");
        RefreshToken rotated = stored("new-refresh");
        when(refreshTokenService.findByToken("old-refresh")).thenReturn(Optional.of(current));
        when(refreshTokenService.verifyExpiration(current)).thenReturn(current);
        when(refreshTokenService.rotate(current)).thenReturn(rotated);
        when(userDetailsService.loadUserByUsername("ada")).thenReturn(new UserDetailsImpl(
                7L, "ada", "ada@example.test", "secret",
                List.of(new SimpleGrantedAuthority("ROLE_USER")), "COMMERCIAL"));
        when(deviceService.isRestrictionActiveForUserId(7L)).thenReturn(false);

        TokenRefreshRequest request = new TokenRefreshRequest();
        request.setRefreshToken("old-refresh");

        TokenRefreshResponse body = (TokenRefreshResponse) controller.refreshtoken(request).getBody();

        assertEquals("new-refresh", body.getRefreshToken());
        assertNotEquals("old-refresh", body.getRefreshToken());
        assertTrue(jwtUtils.validateJwtToken(body.getAccessToken()));
        assertEquals("ada", jwtUtils.getUserNameFromJwtToken(body.getAccessToken()));
        verify(deviceService).validateAndRegisterOnLogin(org.mockito.ArgumentMatchers.eq(7L), any());
    }

    @Test
    void unknownRefreshTokenIsUnauthorized() {
        when(refreshTokenService.findByToken("missing")).thenReturn(Optional.empty());
        TokenRefreshRequest request = new TokenRefreshRequest();
        request.setRefreshToken("missing");

        TokenRefreshException ex = assertThrows(TokenRefreshException.class, () -> controller.refreshtoken(request));

        var error = new TokenControllerAdvice().handleTokenRefreshException(
                ex, new ServletWebRequest(new MockHttpServletRequest()));
        assertEquals(HttpStatus.UNAUTHORIZED.value(), error.getStatus());
        assertTrue(ex.getMessage().contains("not in database"));
    }

    private static RefreshToken stored(String value) {
        UserAccount account = new UserAccount();
        account.setUsername("ada");
        User user = new User();
        user.setId(7L);
        user.setUserAccount(account);
        RefreshToken token = new RefreshToken();
        token.setToken(value);
        token.setUser(user);
        token.setExpiryDate(Instant.now().plusSeconds(3600));
        return token;
    }
}
