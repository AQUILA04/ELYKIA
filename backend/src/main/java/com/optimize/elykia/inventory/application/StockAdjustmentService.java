package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockAdjustmentRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReasonCodeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Service de gestion des ajustements de stock motivés (Lot 4, §6.10).
 */
@Service
@Transactional
@RequiredArgsConstructor
public class StockAdjustmentService {

    private final StockAdjustmentRepository adjustmentRepository;
    private final StockReasonCodeRepository reasonCodeRepository;
    private final ArticlesRepository articlesRepository;
    private final WarehouseStockService warehouseStockService;

    public StockAdjustment createAdjustment(
            Long agencyId, String reasonCode, StockAdjustmentOrigin originType, Long originId,
            String notes, List<Map<String, Object>> lines, String actor) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        StockReasonCode reason = reasonCodeRepository.findByCode(reasonCode)
                .orElseThrow(() -> new CustomValidationException("Motif d'ajustement inconnu : " + reasonCode));
        if (!Boolean.TRUE.equals(reason.getActive())) {
            throw new CustomValidationException("Le motif " + reasonCode + " est désactivé.");
        }
        if (lines == null || lines.isEmpty()) {
            throw new CustomValidationException("Un ajustement doit contenir au moins une ligne.");
        }
        if (lines.size() > 200) {
            throw new CustomValidationException("Un ajustement ne peut pas dépasser 200 lignes.");
        }

        StockAdjustment adj = new StockAdjustment();
        adj.setReference("ADJ-" + LocalDate.now(ZoneOffset.UTC).getYear() + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        adj.setAgencyId(effectiveAgencyId);
        adj.setReasonCode(reason.getCode());
        adj.setOriginType(originType != null ? originType : StockAdjustmentOrigin.MANUAL);
        adj.setOriginId(originId);
        adj.setNotes(notes);
        adj.setCreatedBy(actor);

        for (Map<String, Object> lineMap : lines) {
            Long articleId = ((Number) lineMap.get("articleId")).longValue();
            int delta = ((Number) lineMap.get("quantityDelta")).intValue();
            if (delta == 0) {
                throw new CustomValidationException("La quantité d'ajustement ne peut pas être nulle.");
            }
            if ("OUT".equalsIgnoreCase(reason.getDirection()) && delta > 0) {
                throw new CustomValidationException("Le motif " + reason.getCode() + " n'autorise que des sorties négatives.");
            }
            if ("IN".equalsIgnoreCase(reason.getDirection()) && delta < 0) {
                throw new CustomValidationException("Le motif " + reason.getCode() + " n'autorise que des entrées positives.");
            }
            Articles article = articlesRepository.findById(articleId)
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));
            double unitCost = lineMap.get("unitCost") != null
                    ? ((Number) lineMap.get("unitCost")).doubleValue()
                    : (article.getPurchasePrice() > 0 ? article.getPurchasePrice() : 0.0);

            StockAdjustmentLine line = new StockAdjustmentLine();
            line.setArticleId(articleId);
            line.setQuantityDelta(delta);
            line.setUnitCost(unitCost);
            line.setTotalCost(unitCost * Math.abs(delta));
            line.setImputeUsername(lineMap.get("imputeUsername") != null ? lineMap.get("imputeUsername").toString() : null);
            line.setNotes(lineMap.get("notes") != null ? lineMap.get("notes").toString() : null);
            adj.addLine(line);
        }
        return adjustmentRepository.save(adj);
    }

    public StockAdjustment submit(Long id, String actor) {
        StockAdjustment adj = adjustmentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ajustement introuvable : " + id));
        adj.submit(actor);
        return adjustmentRepository.save(adj);
    }

    public StockAdjustment approveAndPost(Long id, String actor) {
        StockAdjustment adj = adjustmentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ajustement introuvable : " + id));
        if (adj.getStatus() == StockAdjustmentStatus.POSTED) {
            return adj; // idempotence
        }
        adj.approve(actor);
        if (adj.getOriginType() == StockAdjustmentOrigin.TRANSFER && adj.getOriginId() != null) {
            // La quantité en litige sort maintenant : on lève la réservation sans la réattribuer
            warehouseStockService.releaseReservationsForReference(
                    WarehouseReservationType.TRANSFER, adj.getOriginId(), actor, false);
        }

        // Lock positions in ascending articleId order to prevent deadlocks (SKILL §2)
        List<StockAdjustmentLine> sortedLines = adj.getLines().stream()
                .sorted(Comparator.comparing(StockAdjustmentLine::getArticleId))
                .toList();
        for (StockAdjustmentLine line : sortedLines) {
            if (adj.getOriginType() == StockAdjustmentOrigin.RETURN_MISSING) {
                // Manquant sur retour : rien n'est entré au magasin, l'ajustement acte l'imputation au commercial
                continue;
            }
            if (adj.getOriginType() == StockAdjustmentOrigin.RETURN_QUARANTINE) {
                warehouseStockService.scrapFromQuarantine(adj.getAgencyId(), line.getArticleId(), Math.abs(line.getQuantityDelta()));
                continue;
            }
            Articles article = articlesRepository.findById(line.getArticleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + line.getArticleId()));
            WarehouseStockLedgerEntry entry = warehouseStockService.adjustPositionStock(
                    adj.getAgencyId(),
                    article,
                    line.getQuantityDelta(),
                    line.getUnitCost(),
                    "ADJUSTMENT",
                    "STOCK_ADJUSTMENT",
                    adj.getId(),
                    adj.getReference(),
                    "Ajustement " + adj.getReasonCode() + (adj.getNotes() != null ? " : " + adj.getNotes() : ""),
                    actor);
            if (entry != null) {
                entry.setReasonCode(adj.getReasonCode());
            }
        }
        adj.markPosted(actor);
        return adjustmentRepository.save(adj);
    }

    public StockAdjustment reject(Long id, String reason, String actor) {
        StockAdjustment adj = adjustmentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ajustement introuvable : " + id));
        adj.reject(actor, reason);
        if (adj.getOriginType() == StockAdjustmentOrigin.RETURN_QUARANTINE) {
            // Rebut refusé : la marchandise en quarantaine redevient disponible
            for (StockAdjustmentLine line : adj.getLines()) {
                Articles article = articlesRepository.findById(line.getArticleId())
                        .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + line.getArticleId()));
                warehouseStockService.releaseFromQuarantine(adj.getAgencyId(), article, Math.abs(line.getQuantityDelta()),
                        line.getUnitCost(), "STOCK_ADJUSTMENT", adj.getId(), adj.getReference(),
                        "Rebut refusé " + adj.getReference(), actor);
            }
        }
        if (adj.getOriginType() == StockAdjustmentOrigin.TRANSFER && adj.getOriginId() != null) {
            // Écart refusé (marchandise retrouvée) : la quantité en litige redevient disponible
            warehouseStockService.releaseReservationsForReference(
                    WarehouseReservationType.TRANSFER, adj.getOriginId(), actor);
        }
        return adjustmentRepository.save(adj);
    }

    @Transactional(readOnly = true)
    public Page<StockAdjustment> search(
            Long agencyId, StockAdjustmentStatus status, String reasonCode,
            StockAdjustmentOrigin origin, LocalDate from, LocalDate to, Pageable pageable) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        LocalDateTime fromDt = from != null ? from.atStartOfDay() : null;
        LocalDateTime toDt = to != null ? to.plusDays(1).atStartOfDay().minusNanos(1) : null;
        return adjustmentRepository.search(effectiveAgencyId, status, reasonCode, origin, fromDt, toDt, pageable);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getKpis(Long agencyId) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        long pending = adjustmentRepository.countByAgencyIdAndStatus(effectiveAgencyId, StockAdjustmentStatus.SUBMITTED);
        long posted = adjustmentRepository.countByAgencyIdAndStatus(effectiveAgencyId, StockAdjustmentStatus.POSTED);
        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("pendingApprovalCount", pending);
        kpis.put("postedCount", posted);
        return kpis;
    }
}
