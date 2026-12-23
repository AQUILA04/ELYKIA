package com.optimize.common.securities.controllers;

import com.optimize.common.entities.config.CustomMessageSource;
import com.optimize.common.entities.util.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AdviceControllerAccessDeniedTest {

    private AdviceController controller;
    private WebRequest webRequest;

    @BeforeEach
    void setUp() {
        CustomMessageSource source = new CustomMessageSource();
        source.setUseCodeAsDefaultMessage(true);
        controller = new AdviceController(source);
        webRequest = new ServletWebRequest(new MockHttpServletRequest());
    }

    @Test
    void accessDeniedExceptionReturns403WithMessage() {
        ResponseEntity<Response> response = controller.handleAccessDeniedException(
                new AccessDeniedException("Accès non autorisé"), webRequest);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Accès non autorisé", response.getBody().getMessage());
    }

    @Test
    void authorizationDeniedExceptionReturns403() {
        ResponseEntity<Response> response = controller.handleAccessDeniedException(
                new AuthorizationDeniedException("Access Denied", new AuthorizationDecision(false)), webRequest);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Access Denied", response.getBody().getMessage());
    }

    @Test
    void blankOrNullMessageDefaultsToAccesRefuse() {
        ResponseEntity<Response> nullResponse = controller.handleAccessDeniedException(
                new AccessDeniedException(null), webRequest);
        ResponseEntity<Response> blankResponse = controller.handleAccessDeniedException(
                new AccessDeniedException("   "), webRequest);

        assertEquals(HttpStatus.FORBIDDEN, nullResponse.getStatusCode());
        assertNotNull(nullResponse.getBody());
        assertEquals("Accès refusé", nullResponse.getBody().getMessage());

        assertEquals(HttpStatus.FORBIDDEN, blankResponse.getStatusCode());
        assertNotNull(blankResponse.getBody());
        assertEquals("Accès refusé", blankResponse.getBody().getMessage());
    }

    @Test
    void tokenRefreshExceptionReturns401WithoutToken() {
        ResponseEntity<Response> response = controller.handleTokenRefreshException(
                new com.optimize.common.securities.security.jwt.exception.TokenRefreshException(
                        "leaked-refresh-secret", "Refresh token has been revoked."),
                webRequest);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Refresh token invalide ou révoqué", response.getBody().getMessage());
        org.junit.jupiter.api.Assertions.assertFalse(response.getBody().getMessage().contains("leaked-refresh-secret"));
    }
}
