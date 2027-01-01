package com.optimize.elykia.mobilesync.web;

import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.mobilesync.application.MobileActivityLogService;
import com.optimize.elykia.mobilesync.domain.MobileActivityRateLimitExceededException;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogBatchRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v2/mobile/activity-logs")
@RequiredArgsConstructor
@Tag(name = "Mobile Activity Audit", description = "Ingestion par lots des événements d'activité de l'application mobile")
public class MobileActivityLogController {

    private final MobileActivityLogService activityLogService;

    @PostMapping
    @Operation(summary = "Ingère un lot d'événements d'activité mobile (idempotent sur eventId, max 50)")
    public ResponseEntity<?> ingest(
            @Valid @RequestBody MobileActivityLogBatchRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorizationHeader) {
        try {
            int accepted = activityLogService.ingestMobileBatch(request, authorizationHeader);
            int received = request.getEvents() == null ? 0 : request.getEvents().size();
            return ResponseEntity.ok(ResponseUtil.successResponse(
                    Map.of("accepted", accepted, "received", received)));
        } catch (BadCredentialsException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("code", "UNAUTHORIZED", "message", ex.getMessage()));
        } catch (MobileActivityRateLimitExceededException ex) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("code", "RATE_LIMITED", "message", ex.getMessage()));
        }
    }
}
