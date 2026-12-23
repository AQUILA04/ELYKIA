package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.*;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service de lecture paginée et de paramétrage pour le contrat API v2 du stock magasin (§10.4, §10.6).
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StockV2QueryService {

    private static final List<PurchaseOrderStatus> OPEN_PO_STATUSES = List.of(
            PurchaseOrderStatus.SENT, PurchaseOrderStatus.PARTIALLY_RECEIVED);

    private final WarehouseStockPositionRepository positionRepository;
    private final WarehouseStockLedgerEntryRepository ledgerRepository;
    private final WarehouseStockReservationRepository reservationRepository;
    private final ArticleStockLotRepository lotRepository;
    private final ArticlesRepository articlesRepository;
    private final AgencyRepository agencyRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final StockSettingsRepository settingsRepository;
    private final StockReasonCodeRepository reasonCodeRepository;
    private final SupplierRepository supplierRepository;
    private final WarehouseStockService warehouseStockService;

    public record PositionRowDto(
            Long id,
            Long agencyId,
            Long articleId,
            String articleCode,
            String articleName,
            String articleType,
            int onHand,
            int reserved,
            int available,
            int inTransit,
            int quarantine,
            int pendingOrdered,
            Integer minQuantity,
            Integer maxQuantity,
            Integer coverageDays,
            double fifoValue,
            String stockState,
            String abcClass,
            String binLocation,
            boolean frozen,
            Long frozenByCountId) {
    }

    public record PositionsSummaryDto(
            Map<String, Long> countsByState,
            long totalArticles,
            long totalOnHand,
            long totalReserved,
            long totalAvailable,
            long totalInTransit,
            long totalQuarantine,
            long outOfStockCount,
            long reorderCount,
            long dormantCount) {
    }

    public record LedgerSummaryDto(
            long totalEntriesQty,
            long totalReleasesQty,
            long totalMovements,
            double totalEntriesValue,
            double totalReleasesValue) {
    }

    public Page<PositionRowDto> searchPositions(
            Long agencyId, String q, StockState state, Long articleTypeId, String bin, Pageable pageable) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        Page<WarehouseStockPosition> page = positionRepository.searchPositions(
                effectiveAgencyId, normalizeArticleSearch(q), state, articleTypeId, bin, pageable);
        List<Long> articleIds = page.getContent().stream().map(WarehouseStockPosition::getArticleId).distinct().toList();
        Map<Long, Articles> articlesById = articlesRepository.findAllById(articleIds).stream()
                .collect(Collectors.toMap(Articles::getId, Function.identity()));

        List<PositionRowDto> rows = page.getContent().stream()
                .map(pos -> toPositionRow(pos, articlesById.get(pos.getArticleId())))
                .toList();
        return new PageImpl<>(rows, pageable, page.getTotalElements());
    }

    public PositionsSummaryDto summarizePositions(Long agencyId, String q, Long articleTypeId, String bin) {
        return summarizePositionsInScope(warehouseStockService.resolveAgencyId(agencyId), q, articleTypeId, bin);
    }

    /** Synthèse des positions d'une agence déjà résolue ; {@code null} : toutes les agences. */
    public PositionsSummaryDto summarizePositionsInScope(Long effectiveAgencyId, String q, Long articleTypeId, String bin) {
        List<Object[]> grouped = positionRepository.summarizeByState(
                effectiveAgencyId, normalizeArticleSearch(q), articleTypeId, bin);
        Map<String, Long> counts = new LinkedHashMap<>();
        for (StockState s : StockState.values()) {
            counts.put(s.name(), 0L);
        }
        long totalArticles = 0, onHand = 0, reserved = 0, transit = 0, quarantine = 0;
        for (Object[] row : grouped) {
            String stateName = row[0] != null ? row[0].toString() : StockState.NORMAL.name();
            long c = ((Number) row[1]).longValue();
            counts.put(stateName, c);
            totalArticles += c;
            onHand += ((Number) row[2]).longValue();
            reserved += ((Number) row[3]).longValue();
            transit += ((Number) row[4]).longValue();
            quarantine += ((Number) row[5]).longValue();
        }
        return new PositionsSummaryDto(
                counts,
                totalArticles,
                onHand,
                reserved,
                Math.max(0, onHand - reserved),
                transit,
                quarantine,
                counts.getOrDefault(StockState.OUT_OF_STOCK.name(), 0L),
                counts.getOrDefault(StockState.REORDER.name(), 0L),
                counts.getOrDefault(StockState.DORMANT.name(), 0L));
    }

    public Map<String, Object> getArticleStockDetail(Long articleId, Long agencyId) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        Articles article = articlesRepository.findById(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));
        WarehouseStockPosition pos = warehouseStockService.getOrBuildPositionView(effectiveAgencyId, article);
        List<ArticleStockLot> openLots = lotRepository.findOpenLotsForArticleAndAgencyStrictOrderByFifo(
                articleId, effectiveAgencyId, ArticleStockLotStatus.OPEN);
        int openLotsQty = openLots.stream().mapToInt(ArticleStockLot::getQuantityRemaining).sum();
        int onHand = pos.getOnHandQuantity() != null ? pos.getOnHandQuantity() : 0;

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("position", toPositionRow(pos, article));
        detail.put("openLotsCount", openLots.size());
        detail.put("openLotsQuantity", openLotsQty);
        detail.put("lotConsistency", openLotsQty == onHand);
        detail.put("topLots", openLots.stream().limit(5).map(this::toLotMap).toList());
        return detail;
    }

    public List<Map<String, Object>> getArticlePositionsAcrossAgencies(Long articleId) {
        Articles article = articlesRepository.findById(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));
        Map<Long, Agency> agenciesById = agencyRepository.findAll().stream()
                .collect(Collectors.toMap(Agency::getId, Function.identity()));
        return positionRepository.findByArticleId(articleId).stream()
                .map(pos -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    Agency ag = agenciesById.get(pos.getAgencyId());
                    row.put("agencyId", pos.getAgencyId());
                    row.put("agencyCode", ag != null ? ag.getCode() : null);
                    row.put("agencyName", ag != null ? ag.getName() : "Agence #" + pos.getAgencyId());
                    row.put("position", toPositionRow(pos, article));
                    return row;
                })
                .toList();
    }

    public Page<Map<String, Object>> searchArticleLots(Long articleId, Long agencyId, Pageable pageable) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        return lotRepository.pageLotsByAgencyAndArticle(effectiveAgencyId, articleId, pageable).map(this::toLotMap);
    }


    public Page<WarehouseStockLedgerEntry> searchLedgerV2(
            Long agencyId, Long articleId, String q, String movementType, String documentType,
            LocalDate from, LocalDate to, Pageable pageable) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        return ledgerRepository.searchV2(effectiveAgencyId, articleId, q, movementType, documentType, from, to, pageable);
    }

    public LedgerSummaryDto summarizeLedgerV2(
            Long agencyId, Long articleId, String q, String movementType, String documentType,
            LocalDate from, LocalDate to) {
        return summarizeLedgerInScope(warehouseStockService.resolveAgencyId(agencyId), articleId, q, movementType,
                documentType, from, to);
    }

    /** Totaux du journal pour une agence déjà résolue ; {@code null} : toutes les agences. */
    public LedgerSummaryDto summarizeLedgerInScope(
            Long effectiveAgencyId, Long articleId, String q, String movementType, String documentType,
            LocalDate from, LocalDate to) {
        List<Object[]> rows = ledgerRepository.summarizeV2(effectiveAgencyId, articleId, q, movementType, documentType, from, to);
        if (rows.isEmpty()) {
            return new LedgerSummaryDto(0, 0, 0, 0.0, 0.0);
        }
        Object[] r = rows.get(0);
        return new LedgerSummaryDto(
                ((Number) r[0]).longValue(),
                ((Number) r[1]).longValue(),
                ((Number) r[2]).longValue(),
                ((Number) r[3]).doubleValue(),
                ((Number) r[4]).doubleValue());
    }

    public StockSettings getSettings(Long agencyId) {
        if (agencyId != null) {
            return settingsRepository.findByAgencyId(agencyId)
                    .or(() -> settingsRepository.findByAgencyIdIsNull())
                    .orElseGet(() -> StockSettings.defaults(agencyId));
        }
        return settingsRepository.findByAgencyIdIsNull().orElseGet(() -> StockSettings.defaults(null));
    }

    @Transactional
    public StockSettings saveSettings(Long agencyId, StockSettings payload, String actor) {
        StockSettings target = (agencyId != null
                ? settingsRepository.findByAgencyId(agencyId)
                : settingsRepository.findByAgencyIdIsNull())
                .orElseGet(() -> StockSettings.defaults(agencyId));
        if (payload.getBlindCountDefault() != null) target.setBlindCountDefault(payload.getBlindCountDefault());
        if (payload.getSecondCountEnabled() != null) target.setSecondCountEnabled(payload.getSecondCountEnabled());
        if (payload.getFreezeOnCountDefault() != null) target.setFreezeOnCountDefault(payload.getFreezeOnCountDefault());
        if (payload.getToleranceQty() != null) target.setToleranceQty(payload.getToleranceQty());
        if (payload.getTolerancePercent() != null) target.setTolerancePercent(payload.getTolerancePercent());
        if (payload.getToleranceAmount() != null) target.setToleranceAmount(payload.getToleranceAmount());
        if (payload.getManagerApprovalThreshold() != null) target.setManagerApprovalThreshold(payload.getManagerApprovalThreshold());
        if (payload.getPoManagerApprovalThreshold() != null) target.setPoManagerApprovalThreshold(payload.getPoManagerApprovalThreshold());
        if (payload.getReservationExpiryDays() != null) target.setReservationExpiryDays(payload.getReservationExpiryDays());
        if (payload.getDefaultLeadTimeDays() != null) target.setDefaultLeadTimeDays(payload.getDefaultLeadTimeDays());
        if (payload.getPriceTolerancePercent() != null) target.setPriceTolerancePercent(payload.getPriceTolerancePercent());
        target.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        target.setUpdatedBy(actor);
        return settingsRepository.save(target);
    }

    @Transactional
    public List<WarehouseStockPosition> updateThresholds(Long agencyId, List<Map<String, Object>> rows) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        List<WarehouseStockPosition> updated = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Long articleId = row.get("articleId") != null ? ((Number) row.get("articleId")).longValue() : null;
            if (articleId == null) continue;
            WarehouseStockPosition pos = warehouseStockService.lockOrCreatePosition(effectiveAgencyId, articleId);
            if (row.containsKey("minQuantity")) {
                Integer min = row.get("minQuantity") != null ? ((Number) row.get("minQuantity")).intValue() : null;
                pos.setMinQuantity(min);
                pos.setReorderPoint(min);
            }
            if (row.containsKey("maxQuantity")) {
                Integer max = row.get("maxQuantity") != null ? ((Number) row.get("maxQuantity")).intValue() : null;
                pos.setMaxQuantity(max);
                pos.setOptimalStockLevel(max);
            }
            if (row.containsKey("safetyStock")) {
                pos.setSafetyStock(row.get("safetyStock") != null ? ((Number) row.get("safetyStock")).intValue() : null);
            }
            if (row.containsKey("leadTimeDays")) {
                pos.setLeadTimeDays(row.get("leadTimeDays") != null ? ((Number) row.get("leadTimeDays")).intValue() : null);
            }
            if (row.containsKey("binLocation")) {
                pos.setBinLocation(row.get("binLocation") != null ? row.get("binLocation").toString() : null);
            }
            pos.recomputeStockState();
            updated.add(positionRepository.save(pos));
        }
        return updated;
    }

    public List<StockReasonCode> listReasonCodes(boolean activeOnly) {
        return activeOnly
                ? reasonCodeRepository.findByActiveTrueOrderByLabelAsc()
                : reasonCodeRepository.findAllByOrderByLabelAsc();
    }

    @Transactional
    public StockReasonCode saveReasonCode(StockReasonCode payload) {
        if (payload.getCode() == null || payload.getCode().isBlank()) {
            throw new CustomValidationException("Le code du motif est obligatoire.");
        }
        StockReasonCode entity = payload.getId() != null
                ? reasonCodeRepository.findById(payload.getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Motif introuvable : " + payload.getId()))
                : reasonCodeRepository.findByCode(payload.getCode().trim().toUpperCase())
                        .orElseGet(StockReasonCode::new);
        entity.setCode(payload.getCode().trim().toUpperCase());
        entity.setLabel(payload.getLabel());
        if (payload.getDirection() != null) entity.setDirection(payload.getDirection());
        if (payload.getImputable() != null) entity.setImputable(payload.getImputable());
        entity.setApprovalThreshold(payload.getApprovalThreshold());
        if (payload.getActive() != null) entity.setActive(payload.getActive());
        return reasonCodeRepository.save(entity);
    }

    public Page<Supplier> searchSuppliers(String q, boolean activeOnly, Pageable pageable) {
        return supplierRepository.search(q, activeOnly, pageable);
    }

    @Transactional
    public Supplier saveSupplier(Supplier payload, String actor) {
        if (payload.getName() == null || payload.getName().isBlank()) {
            throw new CustomValidationException("Le nom du fournisseur est obligatoire.");
        }
        Supplier entity = payload.getId() != null
                ? supplierRepository.findById(payload.getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Fournisseur introuvable : " + payload.getId()))
                : new Supplier();
        if (entity.getId() == null) {
            String code = (payload.getCode() != null && !payload.getCode().isBlank())
                    ? payload.getCode().trim().toUpperCase()
                    : "SUP-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            entity.setCode(code);
            entity.setCreatedBy(actor);
        }
        entity.setName(payload.getName().trim());
        entity.setContactName(payload.getContactName());
        entity.setPhone(payload.getPhone());
        entity.setEmail(payload.getEmail());
        entity.setAddress(payload.getAddress());
        if (payload.getDefaultLeadTimeDays() != null) entity.setDefaultLeadTimeDays(payload.getDefaultLeadTimeDays());
        entity.setPaymentTerms(payload.getPaymentTerms());
        if (payload.getActive() != null) entity.setActive(payload.getActive());
        return supplierRepository.save(entity);
    }

    @Transactional
    public WarehouseStockReservation updateReservationPriority(Long reservationId, int rank, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new CustomValidationException("Un motif est obligatoire pour modifier la priorité d'une réservation.");
        }
        WarehouseStockReservation res = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Réservation introuvable : " + reservationId));
        res.setPriorityRank(rank);
        res.setPriorityReason(reason);
        return reservationRepository.save(res);
    }

    private PositionRowDto toPositionRow(WarehouseStockPosition pos, Articles article) {
        Double fifoVal = lotRepository.sumRemainingValuationByArticleAndAgency(
                pos.getArticleId(), pos.getAgencyId(), ArticleStockLotStatus.OPEN);
        Integer pendingPo = purchaseOrderRepository.sumPendingOrderedByAgencyAndArticle(
                pos.getAgencyId(), pos.getArticleId(), OPEN_PO_STATUSES);
        return new PositionRowDto(
                pos.getId(),
                pos.getAgencyId(),
                pos.getArticleId(),
                article != null ? article.getCode() : null,
                article != null ? article.getCommercialName() : "Article #" + pos.getArticleId(),
                article != null ? article.getType() : null,
                pos.getOnHandQuantity() != null ? pos.getOnHandQuantity() : 0,
                pos.getReservedQuantity() != null ? pos.getReservedQuantity() : 0,
                pos.availableQuantity(),
                pos.getInTransitQuantity() != null ? pos.getInTransitQuantity() : 0,
                pos.getQuarantineQuantity() != null ? pos.getQuarantineQuantity() : 0,
                pendingPo != null ? pendingPo : 0,
                pos.getMinQuantity() != null ? pos.getMinQuantity() : pos.getReorderPoint(),
                pos.getMaxQuantity() != null ? pos.getMaxQuantity() : pos.getOptimalStockLevel(),
                pos.getCoverageDays(),
                fifoVal != null ? fifoVal : 0.0,
                pos.getStockState() != null ? pos.getStockState().name() : StockState.NORMAL.name(),
                pos.getAbcClass(),
                pos.getBinLocation(),
                pos.isFrozen(),
                pos.getFrozenByCountId());
    }

    /**
     * Le libellé affiché est « TYPE: MARQUE MODELE ». La recherche SQL concatène ces champs avec des espaces,
     * donc le deux-points du libellé ne doit pas empêcher de retrouver l'article.
     */
    static String normalizeArticleSearch(String q) {
        if (q == null || q.isBlank()) {
            return q;
        }
        return q.replace(':', ' ').trim().replaceAll("\\s+", " ");
    }

    private Map<String, Object> toLotMap(ArticleStockLot lot) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", lot.getId());
        m.put("lotCode", lot.getLotCode());
        m.put("agencyId", lot.getAgencyId());
        m.put("parentLotId", lot.getParentLotId());
        m.put("quantityInitial", lot.getQuantityInitial());
        m.put("quantityRemaining", lot.getQuantityRemaining());
        m.put("unitPurchasePrice", lot.getUnitPurchasePrice());
        m.put("entryDate", lot.getEntryDate());
        m.put("sourceType", lot.getSourceType());
        m.put("status", lot.getStatus());
        return m;
    }
}
