package com.optimize.common.securities.security.facade;

import com.optimize.common.securities.dto.DeviceInfoDto;
import com.optimize.common.securities.payload.request.LogoutRequest;
import org.springframework.security.core.Authentication;

import java.util.Optional;

/**
 * Façade unifiée d'authentification du module {@code common-security}.
 * <p>
 * Masque la stratégie cryptographique active ({@link AuthMode#JWT}, {@link AuthMode#HYBRID},
 * {@link AuthMode#OAUTH2} en mode {@link OAuth2ProviderType#EXTERNAL} ou {@link OAuth2ProviderType#EMBEDDED})
 * tout en garantissant que le principal Spring Security reste {@code UserDetailsImpl} hydraté
 * depuis la BDD ELYKIA.
 */
public interface SecurityAuthFacade {

    AuthMode getActiveMode();

    OAuth2ProviderType getActiveOAuth2Provider();

    /**
     * Valide un jeton Bearer brut selon le mode actif et la stratégie correspondante.
     */
    Optional<AuthenticatedTokenResult> authenticateBearerToken(String rawBearerToken);

    /**
     * Émet un couple (accessToken, refreshToken) pour l'authentification Espace Client (Téléphone + OTP + PIN)
     * ou les flux locaux autorisés selon la politique active.
     */
    IssuedTokenPair issueCustomerTokens(Authentication authentication);

    /**
     * Renouvelle les jetons d'un client Espace Client à partir d'un refresh token.
     */
    IssuedTokenPair refreshCustomerTokens(String refreshToken);

    /**
     * Retourne la configuration publique d'authentification pour le canal demandé
     * ({@code web}, {@code mobile}, {@code customer}).
     */
    AuthClientDiscoveryResponse getPublicAuthConfig(String channel);

    /**
     * Construit le profil de session ELYKIA complet pour {@code GET /api/auth/me}
     * en appliquant les contrôles métier (licence, date système, appareil autorisé).
     */
    SessionProfileResponse buildSessionProfile(Authentication authentication, DeviceInfoDto deviceInfo, boolean enforceLicence);

    /**
     * Révoque la session/refresh token courant selon le mode actif et retourne l'URL
     * OIDC {@code end_session_endpoint} le cas échéant.
     */
    LogoutResponse logout(Authentication authentication, LogoutRequest request);

    /**
     * Vérifie que les endpoints legacy (/signin, /refreshtoken) sont autorisés dans le mode courant.
     */
    void requireLegacyPasswordFlowEnabled();
}
