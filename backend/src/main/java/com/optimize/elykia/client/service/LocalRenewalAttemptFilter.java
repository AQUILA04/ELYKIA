package com.optimize.elykia.client.service;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Lit le marqueur de renouvellement local refusé (CH-05 A) pour la requête en cours.
 */
@Component
public class LocalRenewalAttemptFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String attemptId = request.getHeader(LocalRenewalAttemptContext.HEADER);
        if (StringUtils.hasText(attemptId)) {
            LocalRenewalAttemptContext.set(attemptId.trim());
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            LocalRenewalAttemptContext.clear();
        }
    }
}
