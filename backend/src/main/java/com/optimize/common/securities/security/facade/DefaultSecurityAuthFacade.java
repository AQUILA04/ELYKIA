package com.optimize.common.securities.security.facade;

import com.optimize.common.securities.dto.DeviceInfoDto;
import com.optimize.common.securities.exception.InvalidLicenceException;
import com.optimize.common.securities.exception.LegacyAuthDisabledException;
import com.optimize.common.securities.exception.LicenceExpiredException;
import com.optimize.common.securities.models.DeploymentLicence;
import com.optimize.common.securities.models.RefreshToken;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.payload.request.LogoutRequest;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.jwt.JwtUtils;
import com.optimize.common.securities.security.jwt.exception.TokenRefreshException;
import com.optimize.common.securities.security.services.RefreshTokenService;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.security.services.UserDetailsServiceImpl;
import com.optimize.common.securities.service.DeploymentLicenceService;
import com.optimize.common.securities.service.LicenceService;
import com.optimize.common.securities.service.UserAuthorizedDeviceService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Implémentation centrale de {@link SecurityAuthFacade}.
 * Orchestre le routage JWT legacy / OAuth2 (External & Embedded), l'hydratation de session {@code /api/auth/me},
 * la découverte publique {@code /api/auth/config}, la déconnexion/révocation et l'émission de jetons Espace Client.
 */
@Service
@RequiredArgsConstructor
public class DefaultSecurityAuthFacade implements SecurityAuthFacade {

    private static final Logger log = LoggerFactory.getLogger(DefaultSecurityAuthFacade.class);

    private final SecurityAuthProperties properties;
    private final List<TokenValidationStrategy> strategies;
    private final JwtUtils jwtUtils;
    private final RefreshTokenService refreshTokenService;
    private final UserDetailsServiceImpl userDetailsService;
    private final DeploymentLicenceService deploymentLicenceService;
    private final LicenceService licenceService;
    private final UserAuthorizedDeviceService userAuthorizedDeviceService;
    private final UserRepository userRepository;
    private final ObjectProvider<OAuth2TokenRevocationHandler> oauth2RevocationHandlerProvider;
    private final ObjectProvider<EmbeddedCustomerTokenIssuer> embeddedCustomerTokenIssuerProvider;

    private Clock clock = Clock.systemDefaultZone();

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Override
    public AuthMode getActiveMode() {
        return properties.getMode();
    }

    @Override
    public OAuth2ProviderType getActiveOAuth2Provider() {
        return properties.isOAuth2Enabled() ? properties.getOauth2().getProvider() : null;
    }

    @Override
    public Optional<AuthenticatedTokenResult> authenticateBearerToken(String rawBearerToken) {
        Optional<JwtHeaderInspector.JwtHeaderHint> hintOpt = JwtHeaderInspector.inspect(rawBearerToken);
        if (hintOpt.isEmpty()) {
            return Optional.empty();
        }
        JwtHeaderInspector.JwtHeaderHint hint = hintOpt.get();
        if (hint.isNoneAlgorithm()) {
            log.warn("Rejected JWT with alg=none");
            return Optional.empty();
        }
        for (TokenValidationStrategy strategy : strategies) {
            if (strategy.supports(hint)) {
                return strategy.validate(rawBearerToken);
            }
        }
        log.debug("No active TokenValidationStrategy supports alg={} in mode={}", hint.algorithm(), properties.getMode());
        return Optional.empty();
    }

    @Override
    @Transactional
    public IssuedTokenPair issueCustomerTokens(Authentication authentication) {
        if (properties.isEmbeddedOAuth2Active()
                && properties.getCustomerOauth2Policy() == CustomerOAuth2Policy.EMBEDDED_TOKEN_EXCHANGE) {
            EmbeddedCustomerTokenIssuer issuer = embeddedCustomerTokenIssuerProvider.getIfAvailable();
            if (issuer != null) {
                return issuer.issueForCustomer(authentication);
            }
        }
        if (properties.getMode() == AuthMode.OAUTH2
                && !properties.isAllowCustomerPinLocalJwt()
                && properties.getCustomerOauth2Policy() == CustomerOAuth2Policy.OIDC_PKCE) {
            throw new LegacyAuthDisabledException("L'authentification locale client est désactivée : utilisez OAuth2 OIDC.");
        }
        UserDetailsImpl principal = (UserDetailsImpl) authentication.getPrincipal();
        String jwt = jwtUtils.generateJwtToken(principal);
        RefreshToken refreshToken = refreshTokenService.createRefreshToken(principal.getId());
        Instant expiresAt = Instant.now(clock).plusMillis(jwtUtils.getJwtExpirationMs());
        return new IssuedTokenPair(jwt, refreshToken.getToken(), expiresAt, AuthSource.LEGACY_JWT);
    }

    @Override
    @Transactional
    public IssuedTokenPair refreshCustomerTokens(String refreshToken) {
        if (properties.isEmbeddedOAuth2Active()
                && properties.getCustomerOauth2Policy() == CustomerOAuth2Policy.EMBEDDED_TOKEN_EXCHANGE) {
            EmbeddedCustomerTokenIssuer issuer = embeddedCustomerTokenIssuerProvider.getIfAvailable();
            if (issuer != null) {
                try {
                    return issuer.refreshForCustomer(refreshToken);
                } catch (TokenRefreshException ex) {
                    // En mode HYBRID, un refresh token legacy peut encore exister en BDD
                    if (properties.getMode() != AuthMode.HYBRID) {
                        throw ex;
                    }
                }
            }
        }
        RefreshToken stored = refreshTokenService.findByToken(refreshToken)
                .orElseThrow(() -> new TokenRefreshException(refreshToken, "Refresh token introuvable."));
        RefreshToken rotated = properties.isRotateLegacyRefreshToken()
                ? refreshTokenService.rotateRefreshToken(stored)
                : refreshTokenService.verifyExpiration(stored);
        User user = rotated.getUser();
        UserDetailsImpl details = (UserDetailsImpl) userDetailsService.loadUserByUsername(user.getUsername());
        String newAccessToken = jwtUtils.generateJwtToken(details);
        Instant expiresAt = Instant.now(clock).plusMillis(jwtUtils.getJwtExpirationMs());
        return new IssuedTokenPair(newAccessToken, rotated.getToken(), expiresAt, AuthSource.LEGACY_JWT);
    }

    @Override
    public AuthClientDiscoveryResponse getPublicAuthConfig(String channel) {
        AuthMode mode = properties.getMode();
        boolean oauth2Enabled = properties.isOAuth2Enabled();
        OAuth2ProviderType provider = oauth2Enabled ? properties.getOauth2().getProvider() : null;
        AuthClientDiscoveryResponse.OAuth2ClientEndpoints endpoints = oauth2Enabled
                ? buildEndpointsForChannel(channel, provider)
                : null;

        return new AuthClientDiscoveryResponse(
                mode,
                provider,
                properties.isLegacyJwtEnabled(),
                oauth2Enabled,
                properties.getCustomerOauth2Policy(),
                endpoints
        );
    }

    @Override
    public SessionProfileResponse buildSessionProfile(
            Authentication authentication,
            DeviceInfoDto deviceInfo,
            boolean enforceLicence) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserDetailsImpl userDetails)) {
            throw new IllegalStateException("Utilisateur authentifié introuvable dans le contexte de sécurité.");
        }

        if (enforceLicence) {
            DeploymentLicence deploymentLicence = deploymentLicenceService.getLicence();
            if (Objects.isNull(deploymentLicence) || !licenceService.isValidLicence(deploymentLicence.getActivationCode())) {
                log.error("Licence non trouvée ou invalide lors de la construction du profil de session");
                throw new LicenceExpiredException("Aucune licence valide trouvée !");
            }
            if (LocalDate.now(clock).isBefore(deploymentLicence.getIssuedDate())) {
                throw new InvalidLicenceException("La date du système est invalide");
            }
        }

        if (deviceInfo != null && StringUtils.hasText(deviceInfo.getDeviceId())) {
            userAuthorizedDeviceService.validateAndRegisterOnLogin(userDetails.getId(), deviceInfo);
        }

        List<String> roles = userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        boolean deviceRestrictionActive = userAuthorizedDeviceService.isRestrictionActiveForUserId(userDetails.getId());
        boolean mustChangePassword = userRepository.findById(userDetails.getId())
                .map(User::getUserAccount)
                .filter(Objects::nonNull)
                .map(acc -> Boolean.TRUE.equals(acc.getMustChangePassword()))
                .orElse(false);

        AuthSource authSource = AuthSource.LEGACY_JWT;
        if (authentication.getDetails() instanceof ElykiaAuthenticationDetails details && details.authSource() != null) {
            authSource = details.authSource();
        }

        return new SessionProfileResponse(
                userDetails.getId(),
                userDetails.getUsername(),
                userDetails.getEmail(),
                roles,
                userDetails.getProfil(),
                userDetails.getAgencyId(),
                deviceRestrictionActive,
                mustChangePassword,
                authSource,
                properties.getMode()
        );
    }

    @Override
    @Transactional
    public LogoutResponse logout(Authentication authentication, LogoutRequest request) {
        String refreshToken = request != null ? request.getRefreshToken() : null;
        String idTokenHint = request != null ? request.getIdTokenHint() : null;
        String postLogoutRedirectUri = request != null ? request.getPostLogoutRedirectUri() : null;

        if (StringUtils.hasText(refreshToken)) {
            refreshTokenService.revokeByToken(refreshToken);
        } else if (authentication != null && authentication.getPrincipal() instanceof UserDetailsImpl userDetails
                && properties.isLegacyJwtEnabled()) {
            refreshTokenService.revokeAllByUserId(userDetails.getId());
        }

        String endSessionUrl = null;
        OAuth2TokenRevocationHandler revocationHandler = oauth2RevocationHandlerProvider.getIfAvailable();
        if (revocationHandler != null) {
            revocationHandler.revoke(authentication, refreshToken);
            endSessionUrl = revocationHandler.resolveEndSessionUrl(idTokenHint, postLogoutRedirectUri);
        }

        return new LogoutResponse(true, properties.getMode(), endSessionUrl);
    }

    @Override
    public void requireLegacyPasswordFlowEnabled() {
        if (!properties.isLegacyJwtEnabled()) {
            throw new LegacyAuthDisabledException(
                    "L'authentification par mot de passe local est désactivée. Veuillez utiliser la connexion OAuth2 / SSO.");
        }
    }

    private AuthClientDiscoveryResponse.OAuth2ClientEndpoints buildEndpointsForChannel(
            String channel,
            OAuth2ProviderType provider) {
        String normalizedChannel = StringUtils.hasText(channel) ? channel.trim().toLowerCase(Locale.ROOT) : "web";
        if (provider == OAuth2ProviderType.EMBEDDED) {
            var emb = properties.getOauth2().getEmbedded();
            String issuer = stripTrailingSlash(emb.getIssuer());
            String clientId = switch (normalizedChannel) {
                case "mobile" -> emb.getMobileClientId();
                case "customer" -> emb.getCustomerClientId();
                default -> emb.getWebClientId();
            };
            return new AuthClientDiscoveryResponse.OAuth2ClientEndpoints(
                    issuer,
                    issuer + "/oauth2/authorize",
                    issuer + "/oauth2/token",
                    issuer + "/connect/logout",
                    issuer + "/oauth2/revoke",
                    clientId,
                    emb.getScopes(),
                    emb.isRequirePkce(),
                    "S256",
                    "code"
            );
        }

        var ext = properties.getOauth2().getExternal();
        String issuer = stripTrailingSlash(ext.getIssuerUri());
        String authEndpoint = StringUtils.hasText(ext.getAuthorizationUri())
                ? ext.getAuthorizationUri().trim()
                : (StringUtils.hasText(issuer) ? issuer + "/protocol/openid-connect/auth" : null);
        String tokenEndpoint = StringUtils.hasText(ext.getTokenUri())
                ? ext.getTokenUri().trim()
                : (StringUtils.hasText(issuer) ? issuer + "/protocol/openid-connect/token" : null);
        String endSessionEndpoint = StringUtils.hasText(ext.getEndSessionUri())
                ? ext.getEndSessionUri().trim()
                : (StringUtils.hasText(issuer) ? issuer + "/protocol/openid-connect/logout" : null);
        String revocationEndpoint = StringUtils.hasText(ext.getRevocationUri())
                ? ext.getRevocationUri().trim()
                : (StringUtils.hasText(issuer) ? issuer + "/protocol/openid-connect/revoke" : null);

        String clientId = switch (normalizedChannel) {
            case "mobile" -> ext.getMobileClientId();
            case "customer" -> ext.getCustomerClientId();
            default -> ext.getWebClientId();
        };

        return new AuthClientDiscoveryResponse.OAuth2ClientEndpoints(
                StringUtils.hasText(issuer) ? issuer : null,
                authEndpoint,
                tokenEndpoint,
                endSessionEndpoint,
                revocationEndpoint,
                clientId,
                ext.getScopes(),
                true,
                "S256",
                "code"
        );
    }

    private static String stripTrailingSlash(String url) {
        if (!StringUtils.hasText(url)) {
            return "";
        }
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
