package com.optimize.elykia.mobilesync.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Contrats REST du protocole Mobile Sync Engine v2 ({@code /api/v2/mobile/sync/**}).
 * Toutes les entités et relations sont identifiées par leur {@code uid} ({@code sync_uid} UUID immuable).
 */
public final class MobileSyncDtos {

    private MobileSyncDtos() {
    }

    public record CapabilitiesResponse(
            int protocolVersion,
            int retentionDays,
            int historyWindowDays,
            int maxBatchSize,
            long latestCursor,
            Instant serverTimeUtc,
            List<String> bootstrapOrder
    ) {
    }

    public record SyncRecord(
            String entityType,
            UUID uid,
            Long serverId,
            long serverSeq,
            Map<String, Object> payload
    ) {
    }

    public record SyncDelete(
            String entityType,
            UUID uid,
            Long serverId,
            long serverSeq
    ) {
    }

    public record BootstrapResponse(
            String entityType,
            long snapshotCursor,
            List<SyncRecord> items,
            Long nextAfterId,
            boolean hasMore,
            Instant serverTimeUtc
    ) {
    }

    public record PullResponse(
            long nextCursor,
            boolean hasMore,
            List<SyncRecord> upserts,
            List<SyncDelete> deletes,
            Instant serverTimeUtc
    ) {
    }

    public record PushRequest(
            String syncConsentCode,
            String deviceId,
            @NotNull @Valid List<MutationItem> mutations
    ) {
    }

    public record MutationItem(
            @NotNull UUID mutationId,
            @NotBlank String aggregateType,
            @NotNull UUID aggregateUid,
            @NotBlank String operation,
            Map<String, Object> payload,
            List<String> dirtyFields,
            Long baseServerSeq,
            String operationConsentCode
    ) {
    }

    public record MutationResult(
            UUID mutationId,
            String status,
            UUID uid,
            Long serverId,
            Long serverSeq,
            SyncRecord canonicalEntity,
            String errorCode,
            String errorMessage,
            UUID existingEntityUid,
            List<String> mergedFields,
            List<String> serverOverriddenFields
    ) {
        public static MutationResult applied(
                UUID mutationId,
                UUID uid,
                Long serverId,
                Long serverSeq,
                SyncRecord canonicalEntity,
                List<String> mergedFields,
                List<String> serverOverriddenFields
        ) {
            return new MutationResult(
                    mutationId, "APPLIED", uid, serverId, serverSeq, canonicalEntity,
                    null, null, null, mergedFields, serverOverriddenFields
            );
        }

        public static MutationResult rejected(
                UUID mutationId,
                UUID uid,
                String errorCode,
                String errorMessage,
                UUID existingEntityUid
        ) {
            return new MutationResult(
                    mutationId, "REJECTED", uid, null, null, null,
                    errorCode, errorMessage, existingEntityUid, List.of(), List.of()
            );
        }
    }

    public record PushResponse(
            Instant serverTimeUtc,
            long latestCursor,
            List<MutationResult> results
    ) {
    }
}
