package com.optimize.common.securities.security.facade;

import com.optimize.common.securities.exception.LegacyAuthDisabledException;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.jwt.JwtUtils;
import com.optimize.common.securities.security.services.RefreshTokenService;
import com.optimize.common.securities.security.services.UserDetailsServiceImpl;
import com.optimize.common.securities.service.DeploymentLicenceService;
import com.optimize.common.securities.service.LicenceService;
import com.optimize.common.securities.service.UserAuthorizedDeviceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefaultSecurityAuthFacadeTest {

    @Mock private TokenValidationStrategy oauth2Strategy;
    @Mock private TokenValidationStrategy legacyStrategy;
    @Mock private JwtUtils jwtUtils;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private UserDetailsServiceImpl userDetailsService;
    @Mock private DeploymentLicenceService deploymentLicenceService;
    @Mock private LicenceService licenceService;
    @Mock private UserAuthorizedDeviceService userAuthorizedDeviceService;
    @Mock private UserRepository userRepository;
    @Mock private ObjectProvider<OAuth2TokenRevocationHandler> revocationProvider;
    @Mock private ObjectProvider<EmbeddedCustomerTokenIssuer> customerIssuerProvider;

    private SecurityAuthProperties properties;
    private DefaultSecurityAuthFacade facade;

    @BeforeEach
    void setUp() {
        properties = new SecurityAuthProperties();
        facade = new DefaultSecurityAuthFacade(
                properties,
                List.of(oauth2Strategy, legacyStrategy),
                jwtUtils,
                refreshTokenService,
                userDetailsService,
                deploymentLicenceService,
                licenceService,
                userAuthorizedDeviceService,
                userRepository,
                revocationProvider,
                customerIssuerProvider
        );
    }

    @Test
    void discoveryReturnsJwtOnlyByDefault() {
        properties.setMode(AuthMode.JWT);
        var discovery = facade.getPublicAuthConfig("web");

        assertThat(discovery.mode()).isEqualTo(AuthMode.JWT);
        assertThat(discovery.legacyPasswordLoginEnabled()).isTrue();
        assertThat(discovery.oauth2Enabled()).isFalse();
        assertThat(discovery.oauth2()).isNull();
    }

    @Test
    void discoveryReturnsEmbeddedEndpointsPerChannel() {
        properties.setMode(AuthMode.HYBRID);
        properties.getOauth2().setProvider(OAuth2ProviderType.EMBEDDED);
        properties.getOauth2().getEmbedded().setIssuer("https://elykia.example.com/api");

        var mobile = facade.getPublicAuthConfig("mobile");
        assertThat(mobile.mode()).isEqualTo(AuthMode.HYBRID);
        assertThat(mobile.provider()).isEqualTo(OAuth2ProviderType.EMBEDDED);
        assertThat(mobile.oauth2().clientId()).isEqualTo("elykia-mobile");
        assertThat(mobile.oauth2().authorizationEndpoint()).isEqualTo("https://elykia.example.com/api/oauth2/authorize");
        assertThat(mobile.oauth2().tokenEndpoint()).isEqualTo("https://elykia.example.com/api/oauth2/token");
        assertThat(mobile.oauth2().pkceRequired()).isTrue();
        assertThat(mobile.oauth2().codeChallengeMethod()).isEqualTo("S256");
    }

    @Test
    void requireLegacyPasswordFlowThrowsInPureOAuth2Mode() {
        properties.setMode(AuthMode.OAUTH2);
        assertThatThrownBy(() -> facade.requireLegacyPasswordFlowEnabled())
                .isInstanceOf(LegacyAuthDisabledException.class);
    }

    @Test
    void rejectsAlgNoneBeforeInvokingAnyStrategy() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"admin\"}".getBytes(StandardCharsets.UTF_8));

        var result = facade.authenticateBearerToken(header + "." + payload + ".sig");
        assertThat(result).isEmpty();
        verify(oauth2Strategy, never()).validate(any());
        verify(legacyStrategy, never()).validate(any());
    }

    @Test
    void routesRs256TokenOnlyToSupportingStrategy() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"RS256\",\"kid\":\"k1\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"admin\"}".getBytes(StandardCharsets.UTF_8));
        String token = header + "." + payload + ".sig";

        AuthenticatedTokenResult expected = mock(AuthenticatedTokenResult.class);
        when(oauth2Strategy.supports(any())).thenReturn(true);
        when(oauth2Strategy.validate(token)).thenReturn(Optional.of(expected));

        var result = facade.authenticateBearerToken(token);
        assertThat(result).contains(expected);
        verify(legacyStrategy, never()).validate(any());
    }
}
