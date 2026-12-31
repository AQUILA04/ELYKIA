package com.optimize.elykia.tontine.web.dto;

import com.optimize.elykia.tontine.domain.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * DTOs API v2 des Packs Tontine (Lots 3.1 & 3.2).
 * Les champs financiers sensibles ({@code estimatedCost}, {@code estimatedMargin}, {@code estimatedUnitCost})
 * sont strictement masqués (null) hors {@code ROLE_TONTINE_PACK_MANAGE} (RG-48).
 */
public final class TontinePackDtos {

    private TontinePackDtos() {
    }

    public record PackItemRequest(
            Long articleId,
            String salePackMode,
            String packLabel,
            Integer unitsPerPack,
            Integer quantity,
            String slotLabel,
            List<Long> variantArticleIds
    ) {
        public PackItemRequest(Long articleId, String salePackMode, String packLabel, Integer unitsPerPack,
                               Integer quantity) {
            this(articleId, salePackMode, packLabel, unitsPerPack, quantity, null, null);
        }
    }

    public record SavePackRequest(
            Long tontineSessionId,
            String code,
            String name,
            String description,
            String imageObjectKey,
            Boolean scopeAllAgencies,
            Set<Long> agencyIds,
            BigDecimal packPrice,
            Integer quota,
            List<PackItemRequest> items
    ) {
    }

    public record ClosePackRequest(String reason) {
    }

    public record DuplicatePackRequest(Long targetSessionId, String newCode, String newName) {
    }

    public record ChangeMemberPackRequest(Long newPackId, String reason) {
    }

    public record DecideRequest(Boolean approve, String note) {
    }

    public record SubstitutionRequestDto(
            Long originalArticleId,
            Long replacementArticleId,
            Integer quantity,
            String reason
    ) {
    }

    public record PackItemView(
            Long id,
            Long articleId,
            String articleName,
            String salePackMode,
            String packLabel,
            int unitsPerPack,
            int quantity,
            BigDecimal tontineUnitPrice,
            BigDecimal retailLineAmount,
            BigDecimal allocatedLineAmount,
            BigDecimal estimatedUnitCost,
            String slotLabel,
            Long defaultArticleId,
            boolean customizable,
            List<PackVariantView> variants
    ) {
    }

    /** Article au choix d'un poste. Ni coût ni marge : la vue sert aussi au client. */
    public record PackVariantView(Long articleId, String articleName, int sortOrder) {
    }

    public record ShowcasePackView(
            Long id,
            String name,
            String description,
            String imageObjectKey
    ) {
    }

    public record PackView(
            Long id,
            Long tontineSessionId,
            String code,
            String name,
            String description,
            String imageObjectKey,
            boolean scopeAllAgencies,
            Set<Long> agencyIds,
            BigDecimal retailValue,
            BigDecimal packPrice,
            BigDecimal discountAmount,
            BigDecimal discountPercent,
            BigDecimal associatedDailyStake,
            BigDecimal estimatedCost,
            BigDecimal estimatedMargin,
            Integer quota,
            int enrolledCount,
            TontinePackStatus status,
            LocalDateTime publishedAt,
            String publishedBy,
            String closeReason,
            List<PackItemView> items,
            Long catalogPackId,
            Long catalogPackVersionId,
            LocalDate enrollmentStartDate,
            LocalDate enrollmentEndDate,
            BigDecimal proposedDailyStake
    ) {
    }

    /** Conditions d'une offre d'édition. La composition vient du pack du catalogue. */
    public record SaveOfferRequest(
            Long tontineSessionId,
            Long catalogPackId,
            BigDecimal packPrice,
            BigDecimal associatedDailyStake,
            Boolean scopeAllAgencies,
            Set<Long> agencyIds,
            Integer quota,
            LocalDate enrollmentStartDate,
            LocalDate enrollmentEndDate
    ) {
    }

    public record OfferPreviewLine(String articleName, int quantity, BigDecimal unitPrice, BigDecimal lineAmount,
                                   String slotLabel, List<OfferPreviewVariant> variants) {
    }

    /** Variante d'un poste dans l'aperçu ; {@code samePrice} faux bloque l'enregistrement. */
    public record OfferPreviewVariant(String articleName, BigDecimal unitPrice, boolean samePrice) {
    }

    public record OfferPreview(
            Long catalogPackId,
            String code,
            String name,
            int versionNumber,
            BigDecimal retailValue,
            BigDecimal proposedDailyStake,
            List<OfferPreviewLine> lines
    ) {
    }

    public record CarryOverRequest(Long sourceSessionId, Long targetSessionId) {
    }

    public record CarryOverSkipped(String code, String name, String reason) {
    }

    public record CarryOverResult(List<PackView> created, List<CarryOverSkipped> skipped) {
    }

    public record PackHistoryView(
            Long id,
            Long packId,
            String action,
            String actor,
            LocalDateTime occurredAt,
            String reason
    ) {
    }

    public record MemberPackChangeView(
            Long id,
            Long tontineMemberId,
            Long oldPackId,
            Long newPackId,
            String reason,
            TontinePackChangeStatus status,
            String requestedBy,
            String approvedBy,
            LocalDateTime occurredAt
    ,
            java.math.BigDecimal regularizationAmount,
            String memberName,
            String oldPackName,
            String newPackName) {
    }

    public record MemberProgressRow(
            Long memberId,
            Long clientId,
            String clientName,
            String clientPhone,
            String commercialUsername,
            Long packId,
            String packCode,
            String packName,
            BigDecimal packPrice,
            BigDecimal availableContribution,
            BigDecimal projectedBalance,
            BigDecimal shortfall,
            int progressPercent,
            TontinePackProgressStatus status
    ) {
    }

    public record NeedArticleRow(
            LocalDate snapshotDate,
            Long sessionId,
            Long agencyId,
            Long articleId,
            String articleName,
            int maxQty,
            int probableQty,
            int warehouseAvailable,
            int commercialTontineStock,
            int pendingPoQty,
            int toBuyQty
    ) {
    }

    public record PackBreakdownRow(
            Long packId,
            String code,
            String name,
            TontinePackStatus status,
            int enrolledCount,
            Integer quota,
            BigDecimal packPrice,
            BigDecimal retailValue,
            BigDecimal totalCommittedRevenue,
            BigDecimal totalDiscountGranted,
            BigDecimal estimatedTotalMargin
    ) {
    }

    public record PackDashboardView(
            Long sessionId,
            long totalPacks,
            long publishedPacks,
            long packEnrolledMembers,
            long freeFormulaMembers,
            long reachedCount,
            long onTrackCount,
            long behindCount,
            BigDecimal totalPackCommittedRevenue,
            BigDecimal totalDiscountGranted,
            BigDecimal estimatedTotalMargin,
            List<PackBreakdownRow> packs
    ) {
    }

    public record SubstitutionView(
            Long id,
            Long deliveryId,
            Long originalArticleId,
            Long replacementArticleId,
            int quantity,
            String reason,
            TontinePackSubstitutionStatus status,
            String requestedBy,
            String decidedBy,
            LocalDateTime decidedAt,
            LocalDateTime createdAt,
            String memberName,
            String originalArticleName,
            String replacementArticleName
    ) {
    }

    public record PackHandoverSettlementPreview(
            Long memberId,
            Long packId,
            String packName,
            BigDecimal packPrice,
            BigDecimal availableContribution,
            BigDecimal surplusAmount,
            BigDecimal topupRequired,
            String surplusPayoutMode,
            /** V2-K6 : équilibrage proposé, une ligne par pack suivi. */
            java.util.List<PackBalanceLine> packs
    ) {
    }

    public record PackBalanceLine(Long packId, String packName, BigDecimal packPrice, BigDecimal ownBalance,
                                  BigDecimal receivedFromOthers, BigDecimal missing) {
    }

    public record MemberPackView(Long packId, String packName, java.math.BigDecimal dailyStake,
                                 java.time.LocalDate startDate, List<PackSlotView> slots, boolean editable) {
    }

    /** Choix demandé : un article pour un poste d'un pack. */
    public record PackChoiceRequest(Long packId, Long packItemId, Long articleId) {
    }

    public record UpdatePackChoicesRequest(List<PackChoiceRequest> choices) {
    }

    /** Composition effective d'un poste : ce que le membre recevra. Ni coût ni marge. */
    public record PackSlotView(
            Long packItemId,
            String slotLabel,
            int quantity,
            Long articleId,
            String articleName,
            Long defaultArticleId,
            String defaultArticleName,
            boolean customized,
            boolean customizable,
            List<PackVariantView> variants
    ) {
    }

    public record RegularizationRequest(java.math.BigDecimal amount, String reference) {
    }
}
