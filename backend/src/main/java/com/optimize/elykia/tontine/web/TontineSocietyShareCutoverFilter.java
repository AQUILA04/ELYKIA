package com.optimize.elykia.tontine.web;

import com.optimize.elykia.tontine.application.TontineSocietyShareV3CutoverService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Pendant la bascule V3, les écritures tontine sont refusées.
 * La lecture de l'écran de progression reste ouverte.
 */
@Component
@Order(110)
@RequiredArgsConstructor
public class TontineSocietyShareCutoverFilter extends OncePerRequestFilter {

    private final TontineSocietyShareV3CutoverService cutoverService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String method = request.getMethod();
        if ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method)) {
            return true;
        }
        String path = request.getRequestURI();
        if (path == null) {
            return true;
        }
        if (path.contains("/allocation-migration/")) {
            return true;
        }
        return !(path.contains("/tontine") || path.contains("/customer/tontine"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (cutoverService.writesBlocked()) {
            response.sendError(HttpServletResponse.SC_CONFLICT,
                    "Recalcul des parts société en cours. Les opérations tontine sont temporairement suspendues.");
            return;
        }
        filterChain.doFilter(request, response);
    }
}
