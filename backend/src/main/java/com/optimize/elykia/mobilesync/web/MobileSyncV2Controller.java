package com.optimize.elykia.mobilesync.web;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.elykia.mobilesync.application.MobileSyncPullService;
import com.optimize.elykia.mobilesync.application.MobileSyncPushService;
import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.BootstrapResponse;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.CapabilitiesResponse;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.MutationResult;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.PullResponse;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.PushRequest;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.PushResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/**
 * Contrôleur unifié du Mobile Sync Engine v2 ({@code /api/v2/mobile/sync/**}).
 * Cloisonne strictement chaque requête sur l'utilisateur authentifié ({@link UserDetailsImpl}).
 */
@RestController
@RequestMapping("api/v2/mobile/sync")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "Mobile Sync Engine v2", description = "Initialisation résumable, delta pull monotone et push batch idempotent par sync_uid")
public class MobileSyncV2Controller {

    private final MobileSyncPullService pullService;
    private final MobileSyncPushService pushService;
    private final com.optimize.elykia.mobilesync.application.MobileActivityLogService mobileActivityLogService;

    @GetMapping("/capabilities")
    @Operation(summary = "Découverte du protocole Sync v2, fenêtre de rétention et curseur courant")
    public ResponseEntity<Response> capabilities() {
        CapabilitiesResponse response = pullService.getCapabilities();
        return ResponseEntity.ok(ResponseUtil.successResponse(response, "Capacités Sync v2 récupérées."));
    }

    @GetMapping("/bootstrap")
    @Operation(summary = "Bootstrap initial paginé par keyset (parents avant enfants, en sync_uid)")
    public ResponseEntity<Response> bootstrap(
            @RequestParam("entityType") String entityTypeRaw,
            @RequestParam(value = "afterId", defaultValue = "0") long afterId,
            @RequestParam(value = "limit", defaultValue = "300") int limit,
            @RequestParam(value = "snapshotCursor", required = false) Long snapshotCursor
    ) {
        UserDetailsImpl user = requireCurrentUser();
        SyncEntityType entityType = SyncEntityType.fromCode(entityTypeRaw)
                .orElseThrow(() -> new CustomValidationException("entityType invalide : " + entityTypeRaw));
        BootstrapResponse response = pullService.bootstrap(
                entityType, user.getUsername(), user.getAgencyId(), afterId, limit, snapshotCursor
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(response, "Page bootstrap récupérée."));
    }

    @GetMapping("/pull")
    @Operation(summary = "Delta pull incrémental depuis le dernier curseur monotone (upserts + tombstones DELETE)")
    public ResponseEntity<Response> pull(
            @RequestParam(value = "cursor", defaultValue = "0") long cursor,
            @RequestParam(value = "limit", defaultValue = "300") int limit
    ) {
        UserDetailsImpl user = requireCurrentUser();
        PullResponse response = pullService.pull(cursor, user.getUsername(), user.getAgencyId(), limit);
        return ResponseEntity.ok(ResponseUtil.successResponse(response, "Delta synchronisé."));
    }

    @PostMapping("/push")
    @Operation(summary = "Push batch topologique idempotent (zéro id_mappings, résolution directe par sync_uid)")
    public ResponseEntity<Response> push(@Valid @RequestBody PushRequest request) {
        UserDetailsImpl user = requireCurrentUser();
        PushResponse response;
        try {
            response = pushService.push(request, user.getUsername(), user.getAgencyId());
        } catch (RuntimeException ex) {
            int count = request != null && request.mutations() != null ? request.mutations().size() : 0;
            mobileActivityLogService.recordServerEvent(
                    "SYNC",
                    "SYNC_PUSH_FAILED",
                    user.getUsername(),
                    user.getProfil(),
                    user.getAgencyId(),
                    "SYNC_BATCH",
                    null,
                    "Échec serveur lot Sync v2 : " + ex.getMessage(),
                    Map.of("totalMutations", count)
            );
            throw ex;
        }
        recordPushAudit(user, response);
        return ResponseEntity.ok(ResponseUtil.successResponse(response, "Lot de mutations traité."));
    }

    private void recordPushAudit(UserDetailsImpl user, PushResponse response) {
        if (response == null || response.results() == null || response.results().isEmpty()) {
            return;
        }
        long total = response.results().size();
        long errors = response.results().stream()
                .filter(r -> r.errorCode() != null || "REJECTED".equalsIgnoreCase(r.status()) || "ERROR".equalsIgnoreCase(r.status()))
                .count();
        long conflicts = response.results().stream()
                .filter(r -> "CONFLICT".equalsIgnoreCase(r.status())
                        || (r.serverOverriddenFields() != null && !r.serverOverriddenFields().isEmpty()))
                .count();
        String eventType;
        if (errors == total) {
            eventType = "SYNC_PUSH_REJECTED";
        } else if (errors > 0) {
            eventType = "SYNC_PUSH_PARTIAL_ERROR";
        } else if (conflicts > 0) {
            eventType = "SYNC_CONFLICT_SERVER";
        } else {
            eventType = "SYNC_PUSH_PROCESSED";
        }
        String message = String.format("Lot Sync v2 traité : %d mutation(s), %d erreur(s), %d conflit(s)", total, errors, conflicts);
        mobileActivityLogService.recordServerEvent(
                "SYNC",
                eventType,
                user.getUsername(),
                user.getProfil(),
                user.getAgencyId(),
                "SYNC_BATCH",
                null,
                message,
                Map.of(
                        "totalMutations", total,
                        "errorCount", errors,
                        "conflictCount", conflicts,
                        "latestCursor", response.latestCursor()
                )
        );
    }

    @PostMapping("/media")
    @Operation(summary = "Synchronisation asynchrone des médias client identifiés par clientUid")
    public ResponseEntity<Response> pushMedia(
            @RequestHeader("Idempotency-Key") UUID mutationId,
            @RequestBody Map<String, Object> body
    ) {
        UserDetailsImpl user = requireCurrentUser();
        Object rawClientUid = body.get("clientUid");
        if (rawClientUid == null || rawClientUid.toString().isBlank()) {
            throw new CustomValidationException("clientUid est obligatoire.");
        }
        UUID clientUid = UUID.fromString(rawClientUid.toString().trim());
        MutationResult result = pushService.pushClientMedia(
                mutationId,
                clientUid,
                body.get("profilPhoto") != null ? body.get("profilPhoto").toString() : null,
                body.get("cardPhoto") != null ? body.get("cardPhoto").toString() : null,
                body.get("cardType") != null ? body.get("cardType").toString() : null,
                body.get("cardNumber") != null ? body.get("cardNumber").toString() : null,
                user.getUsername(),
                user.getAgencyId()
        );
        mobileActivityLogService.recordServerEvent(
                "SYNC",
                "SYNC_MEDIA_UPLOADED",
                user.getUsername(),
                user.getProfil(),
                user.getAgencyId(),
                "CLIENT",
                clientUid.toString(),
                "Média client synchronisé (" + result.status() + ")",
                Map.of("mutationId", mutationId.toString(), "status", String.valueOf(result.status()))
        );
        return ResponseEntity.ok(ResponseUtil.successResponse(result, "Média synchronisé."));
    }

    private UserDetailsImpl requireCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserDetailsImpl user)) {
            throw new AccessDeniedException("Utilisateur authentifié requis pour la synchronisation mobile.");
        }
        return user;
    }
}
