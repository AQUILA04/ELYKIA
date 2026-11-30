package com.optimize.elykia.sale.web;

import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.sale.application.SaleSyncFailureService;
import com.optimize.elykia.sale.application.SaleSyncFailureTexts;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;

/**
 * Enregistre les HTTP 400 de la synchronisation des ventes, sans changer la réponse du téléphone.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class SaleSyncFailureFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SaleSyncFailureFilter.class);
    private final SaleSyncFailureService failures;

    public SaleSyncFailureFilter(SaleSyncFailureService failures) {
        this.failures = failures;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return true;
        }
        boolean legacy = "PATCH".equalsIgnoreCase(request.getMethod()) && uri.contains("/api/v1/credits/distribute-articles");
        boolean current = "POST".equalsIgnoreCase(request.getMethod()) && uri.endsWith("/api/v2/sales/distributions");
        return !legacy && !current;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        ContentCachingRequestWrapper wrappedRequest = new ContentCachingRequestWrapper(request, 256 * 1024);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(wrappedRequest, wrappedResponse);
        } finally {
            try {
                if (wrappedResponse.getStatus() == HttpServletResponse.SC_BAD_REQUEST) {
                    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                    String commercial = authentication == null ? null : authentication.getName();
                    failures.record(
                            AgencyContext.getCurrentAgencyId(),
                            commercial,
                            SaleSyncFailureTexts.reference(wrappedRequest.getContentAsByteArray()),
                            SaleSyncFailureTexts.message(wrappedResponse.getContentAsByteArray()),
                            request.getRequestURI());
                }
            } catch (RuntimeException exception) {
                log.warn("Historique de synchro non écrit : {}", exception.getMessage());
            }
            wrappedResponse.copyBodyToResponse();
        }
    }
}
