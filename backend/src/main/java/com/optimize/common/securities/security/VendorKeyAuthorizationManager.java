package com.optimize.common.securities.security;

import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Supplier;

/**
 * Autorise les opérations de licence de l'éditeur sur présentation de l'en-tête
 * {@value #HEADER}. Sans clé configurée, ces opérations sont fermées.
 */
final class VendorKeyAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    static final String HEADER = "X-Vendor-Key";

    private final String expectedKey;

    VendorKeyAuthorizationManager(String expectedKey) {
        this.expectedKey = expectedKey;
    }

    @Override
    public AuthorizationResult authorize(Supplier<? extends Authentication> authentication,
                                         RequestAuthorizationContext context) {
        String provided = context.getRequest().getHeader(HEADER);
        boolean granted = StringUtils.hasText(expectedKey)
                && provided != null
                && MessageDigest.isEqual(
                        expectedKey.getBytes(StandardCharsets.UTF_8),
                        provided.getBytes(StandardCharsets.UTF_8));
        return new AuthorizationDecision(granted);
    }
}
