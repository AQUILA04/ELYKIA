package com.optimize.common.securities.security.services;

import com.optimize.common.securities.models.RefreshToken;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.repository.RefreshTokenRepository;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.jwt.exception.TokenRefreshException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private UserRepository userRepository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService();
        ReflectionTestUtils.setField(service, "refreshTokenRepository", refreshTokenRepository);
        ReflectionTestUtils.setField(service, "userRepository", userRepository);
        ReflectionTestUtils.setField(service, "refreshTokenDurationMs", 1209600000L);
    }

    @Test
    void expiredTokenIsDeletedAndRejected() {
        RefreshToken token = token("old", Instant.now().minusSeconds(5));

        TokenRefreshException ex = assertThrows(TokenRefreshException.class, () -> service.verifyExpiration(token));

        verify(refreshTokenRepository).delete(token);
        assertTrue(ex.getMessage().contains("expired"));
        assertEquals("old", ex.getToken());
    }

    @Test
    void rotateReplacesThePresentedToken() {
        RefreshToken current = token("old", Instant.now().plusSeconds(60));
        when(refreshTokenRepository.save(org.mockito.ArgumentMatchers.any())).thenAnswer(invocation -> invocation.getArgument(0));

        RefreshToken next = service.rotate(current);

        verify(refreshTokenRepository).delete(current);
        verify(refreshTokenRepository).flush();
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(saved.capture());
        assertEquals(current.getUser(), next.getUser());
        assertNotEquals("old", next.getToken());
        assertTrue(next.getExpiryDate().isAfter(Instant.now()));
    }

    private static RefreshToken token(String value, Instant expiry) {
        UserAccount account = new UserAccount();
        account.setUsername("ada");
        User user = new User();
        user.setId(7L);
        user.setUserAccount(account);
        RefreshToken token = new RefreshToken();
        token.setToken(value);
        token.setUser(user);
        token.setExpiryDate(expiry);
        return token;
    }
}
