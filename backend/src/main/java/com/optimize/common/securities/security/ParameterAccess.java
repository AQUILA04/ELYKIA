package com.optimize.common.securities.security;

import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.util.AuthorityConstant;
import com.optimize.common.securities.util.ProfilConstant;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.Set;

/**
 * Règles d'accès aux paramètres de l'application.
 *
 * <p>Les autorités Spring sont les permissions de l'utilisateur, pas son profil : il n'existe
 * pas de {@code ROLE_GESTIONNAIRE}. Le gestionnaire est donc reconnu par son profil.</p>
 */
final class ParameterAccess {

    private static final Set<String> SUPERVISOR_AUTHORITIES = Set.of("ROLE_ADMIN", "ROLE_ROOT");
    private static final Set<String> SUPERVISOR_PROFILES = Set.of("GESTIONNAIRE", "ADMIN", "SUPER_ADMIN");

    private ParameterAccess() {
    }

    /** Lecture : tout utilisateur connecté, hors compte client. */
    static AuthorizationManager<RequestAuthorizationContext> staff() {
        return (authentication, context) -> {
            Authentication user = authentication.get();
            return new AuthorizationDecision(isUser(user) && !isCustomer(user));
        };
    }

    /** Écriture : gestionnaire et administrateurs. */
    static AuthorizationManager<RequestAuthorizationContext> supervisor() {
        return (authentication, context) -> {
            Authentication user = authentication.get();
            return new AuthorizationDecision(isUser(user)
                    && (hasAny(user, SUPERVISOR_AUTHORITIES)
                    || (user.getPrincipal() instanceof UserDetailsImpl details
                    && details.getProfil() != null
                    && SUPERVISOR_PROFILES.contains(details.getProfil()))));
        };
    }

    private static boolean isUser(Authentication authentication) {
        // L'utilisateur anonyme a un principal de type String.
        return authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof UserDetailsImpl;
    }

    /**
     * Un compte client se reconnaît à son profil : {@code ROLE_CLIENT} est aussi une permission
     * du personnel, que l'administrateur détient.
     */
    private static boolean isCustomer(Authentication authentication) {
        String profil = ((UserDetailsImpl) authentication.getPrincipal()).getProfil();
        return profil != null
                ? ProfilConstant.CLIENT_PROFIL.equalsIgnoreCase(profil)
                : hasAny(authentication, Set.of(AuthorityConstant.CLIENT));
    }

    private static boolean hasAny(Authentication authentication, Set<String> authorities) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authorities::contains);
    }
}
