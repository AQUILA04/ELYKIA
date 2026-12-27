package com.optimize.elykia.mobilesync.web;

import com.optimize.elykia.mobilesync.domain.MobileSyncCursorExpiredException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * Traduit l'expiration de curseur (client hors ligne > 35 jours) en HTTP 410 GONE
 * avec le code structuré {@code RESET_REQUIRED} pour déclencher un re-bootstrap
 * préservant {@code sync_outbox}.
 */
@RestControllerAdvice(assignableTypes = MobileSyncV2Controller.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MobileSyncExceptionHandler {

    @ExceptionHandler(MobileSyncCursorExpiredException.class)
    public ResponseEntity<Map<String, Object>> handleCursorExpired(MobileSyncCursorExpiredException ex) {
        return ResponseEntity.status(HttpStatus.GONE).body(Map.of(
                "code", "RESET_REQUIRED",
                "message", ex.getMessage(),
                "requestedCursor", ex.getRequestedCursor(),
                "oldestAvailableSeq", ex.getOldestAvailableSeq()
        ));
    }
}
