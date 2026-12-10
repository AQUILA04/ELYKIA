package com.optimize.common.securities.security;

import com.optimize.common.securities.security.facade.AuthenticatedTokenResult;
import com.optimize.common.securities.security.facade.ElykiaAuthenticationDetails;
import com.optimize.common.securities.security.facade.SecurityAuthFacade;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Filtre HTTP unique qui délègue la validation de tout jeton {@code Authorization: Bearer}
 * à {@link SecurityAuthFacade} (JWT HS256 legacy, OAuth2 externe ou OAuth2 embarqué)
 * tout en garantissant un principal {@code UserDetailsImpl} pour les filtres aval
 * ({@code DeviceAuthorizationFilter}, {@code AgencyScopeFilter}).
 */
@RequiredArgsConstructor
public class UnifiedBearerAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(UnifiedBearerAuthenticationFilter.class);

    private final SecurityAuthFacade securityAuthFacade;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        try {
            String token = parseBearer(request);
            if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                Optional<AuthenticatedTokenResult> resultOpt = securityAuthFacade.authenticateBearerToken(token);
                if (resultOpt.isPresent()) {
                    AuthenticatedTokenResult result = resultOpt.get();
                    if (result.authentication() instanceof AbstractAuthenticationToken authToken) {
                        WebAuthenticationDetails webDetails = new WebAuthenticationDetailsSource().buildDetails(request);
                        authToken.setDetails(new ElykiaAuthenticationDetails(
                                webDetails,
                                result.source(),
                                result.issuer(),
                                result.subject(),
                                result.tokenId(),
                                result.expiresAt()
                        ));
                    }
                    SecurityContextHolder.getContext().setAuthentication(result.authentication());
                }
            }
        } catch (Exception ex) {
            SecurityContextHolder.clearContext();
            log.warn("Cannot set user authentication via SecurityAuthFacade: {}", ex.getMessage());
        }

        filterChain.doFilter(request, response);
    }

    private String parseBearer(HttpServletRequest request) {
        String headerAuth = request.getHeader("Authorization");
        if (StringUtils.hasText(headerAuth) && headerAuth.startsWith("Bearer ")) {
            String token = headerAuth.substring(7).trim();
            return StringUtils.hasText(token) ? token : null;
        }
        return null;
    }
}
