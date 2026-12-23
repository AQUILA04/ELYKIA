package com.optimize.common.securities.security.jwt.advice;

import com.optimize.common.securities.exception.LegacyAuthDisabledException;
import com.optimize.common.securities.exception.RateLimitExceededException;
import com.optimize.common.securities.payload.response.ErrorMessage;
import com.optimize.common.securities.security.jwt.exception.TokenRefreshException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;

import java.time.LocalDate;
import java.util.Map;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TokenControllerAdvice {

    @ExceptionHandler(value = TokenRefreshException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ErrorMessage handleTokenRefreshException(TokenRefreshException ex, WebRequest request) {
        return new ErrorMessage(
                HttpStatus.UNAUTHORIZED.value(),
                LocalDate.now(),
                TokenRefreshException.CLIENT_MESSAGE,
                request.getDescription(false));
    }

    @ExceptionHandler(value = LegacyAuthDisabledException.class)
    public ResponseEntity<Map<String, Object>> handleLegacyAuthDisabled(LegacyAuthDisabledException ex) {
        return ResponseEntity.status(HttpStatus.GONE).body(Map.of(
                "status", HttpStatus.GONE.value(),
                "code", LegacyAuthDisabledException.ERROR_CODE,
                "message", ex.getMessage()
        ));
    }

    @ExceptionHandler(value = RateLimitExceededException.class)
    public ResponseEntity<Map<String, Object>> handleRateLimitExceeded(RateLimitExceededException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(Map.of(
                        "status", HttpStatus.TOO_MANY_REQUESTS.value(),
                        "code", RateLimitExceededException.ERROR_CODE,
                        "message", ex.getMessage(),
                        "retryAfterSeconds", ex.getRetryAfterSeconds()
                ));
    }
}
