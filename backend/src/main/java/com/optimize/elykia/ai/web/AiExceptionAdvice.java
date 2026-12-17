package com.optimize.elykia.ai.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.ai.domain.AiProviderUnavailableException;
import com.optimize.elykia.ai.domain.AiRateLimitExceededException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * Traduit les erreurs IA dédiées en codes HTTP explicites (503 saturation LLM, 429 quota utilisateur).
 */
@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@Slf4j(topic = "EventLog")
public class AiExceptionAdvice {

    @ExceptionHandler(AiProviderUnavailableException.class)
    public ResponseEntity<Response> handleProviderUnavailable(AiProviderUnavailableException ex) {
        log.warn("ai.provider.unavailable: {}", ex.getMessage(), ex);
        return new ResponseEntity<>(
                ResponseUtil.errorResponse(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage()),
                HttpStatus.SERVICE_UNAVAILABLE);
    }

    @ExceptionHandler(AiRateLimitExceededException.class)
    public ResponseEntity<Response> handleRateLimitExceeded(AiRateLimitExceededException ex) {
        log.info("ai.rate_limit.exceeded: {}", ex.getMessage());
        return new ResponseEntity<>(
                ResponseUtil.errorResponse(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage()),
                HttpStatus.TOO_MANY_REQUESTS);
    }
}
