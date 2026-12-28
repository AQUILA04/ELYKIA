package com.optimize.common.securities.security.oauth2;

import com.optimize.common.securities.security.facade.JwtHeaderInspector;
import com.optimize.common.securities.security.facade.SecurityAuthProperties;
import com.optimize.common.securities.security.jwt.JwtUtils;
import com.optimize.common.securities.security.services.UserDetailsServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
class LegacyJwtTokenStrategyTest {

    @Mock
    private JwtUtils jwtUtils;
    @Mock
    private UserDetailsServiceImpl userDetailsService;

    private LegacyJwtTokenStrategy strategy;

    @BeforeEach
    void setUp() {
        strategy = new LegacyJwtTokenStrategy(jwtUtils, userDetailsService, new SecurityAuthProperties());
    }

    @Test
    void acceptsHs256Hs384AndHs512SessionTokens() {
        assertTrue(strategy.supports(hint("HS256")));
        assertTrue(strategy.supports(hint("HS384")));
        assertTrue(strategy.supports(hint("HS512")));
    }

    @Test
    void rejectsAsymmetricAndMissingHeaders() {
        assertFalse(strategy.supports(hint("RS256")));
        assertFalse(strategy.supports(null));
    }

    private static JwtHeaderInspector.JwtHeaderHint hint(String algorithm) {
        return new JwtHeaderInspector.JwtHeaderHint(algorithm, null, "JWT");
    }
}
