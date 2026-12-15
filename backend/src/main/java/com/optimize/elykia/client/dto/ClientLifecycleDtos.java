package com.optimize.elykia.client.dto;

import com.optimize.elykia.client.entity.ClientFieldChangeHistory;
import com.optimize.elykia.client.entity.ClientStatusHistory;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs pour la bascule annuelle, l'historique et la recherche agence exacte (CH-06 A).
 */
public final class ClientLifecycleDtos {

    private ClientLifecycleDtos() {
    }

    public record RolloverRequest(
            Integer targetYear,
            LocalDate cutoffDate,
            Boolean excludePromoters,
            String note
    ) {
    }

    public record RolloverResult(
            Long runId,
            int targetYear,
            LocalDate cutoffDate,
            boolean excludePromoters,
            long affectedCount,
            long remainingActiveCount,
            long pendingKeptCount,
            LocalDateTime executedAt,
            String executedBy
    ) {
    }

    public record StatusHistoryItem(
            Long id,
            ClientActivationStatus previousStatus,
            ClientActivationStatus newStatus,
            LocalDateTime changedAt,
            String changedBy,
            ClientChangeSource source,
            String reason,
            LocalDateTime capturedAt
    ) {
        public static StatusHistoryItem from(ClientStatusHistory entity) {
            return new StatusHistoryItem(
                    entity.getId(),
                    entity.getPreviousStatus(),
                    entity.getNewStatus(),
                    entity.getChangedAt(),
                    entity.getChangedBy(),
                    entity.getSource(),
                    entity.getReason(),
                    entity.getCapturedAt());
        }
    }

    public record FieldChangeItem(
            Long id,
            String renewalBatchId,
            String fieldName,
            String oldValue,
            String newValue,
            LocalDateTime capturedAt,
            LocalDateTime changedAt,
            String changedBy,
            ClientChangeSource source
    ) {
        public static FieldChangeItem from(ClientFieldChangeHistory entity) {
            return new FieldChangeItem(
                    entity.getId(),
                    entity.getRenewalBatchId(),
                    entity.getFieldName(),
                    entity.getOldValue(),
                    entity.getNewValue(),
                    entity.getCapturedAt(),
                    entity.getChangedAt(),
                    entity.getChangedBy(),
                    entity.getSource());
        }
    }

    public record ClientHistoryResponse(
            Long clientId,
            ClientActivationStatus currentStatus,
            Integer activeCycleYear,
            LocalDateTime capturedAt,
            LocalDateTime lastRenewedAt,
            String lastRenewedBy,
            List<StatusHistoryItem> statusHistory,
            List<FieldChangeItem> fieldChanges
    ) {
    }

    /**
     * Réponse de recherche agence par numéro exact (CH-06 A).
     * Si {@code outcome == CLAIMABLE}, la fiche complète est renvoyée pour ajout dans « Clients existants ».
     * Si {@code outcome == ASSIGNED_OTHER_COMMERCIAL}, seul le nom du commercial titulaire est renvoyé (aucune fuite de portefeuille).
     */
    public record AgencyLookupResponse(
            String outcome,
            String message,
            String assignedCommercialUsername,
            ClientRespDto client
    ) {
    }

    public record ArchiveRequest(String reason) {
    }

    public record ArchiveBatchResult(
            long archivedCount,
            long skippedWithOngoingOperationsCount,
            LocalDateTime executedAt,
            String executedBy
    ) {
    }

    /** Ligne d'un client dormant dans la prévisualisation d'archivage (PU-06). */
    public record ArchivePreviewItem(
            Long clientId,
            String code,
            String fullName,
            String phone,
            String commercialUsername,
            boolean archivable,
            List<String> blockers
    ) {
    }

    /** Prévisualisation de l'archivage des dormants d'une agence (RG-34, RG-35). */
    public record ArchivePreview(
            Long agencyId,
            long dormantCount,
            long archivableCount,
            long protectedByOngoingOpsCount,
            List<ArchivePreviewItem> items
    ) {
    }

    public record ArchiveAgencyRequest(Long agencyId, Boolean confirm, String reason) {
    }
}
