package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service de gestion des campagnes d'inventaire (complet, tournant, ciblé, comptage à l'aveugle,
 * second comptage sur seuil de tolérance, gel ciblé par position, approbation & passage en stock) — Lot 4 (§6.9).
 */
@Service
@Transactional
@RequiredArgsConstructor
public class StockCountService {

    private final StockCountRepository countRepository;
    private final StockCountLineRepository lineRepository;
    private final WarehouseStockPositionRepository positionRepository;
    private final ArticlesRepository articlesRepository;
    private final WarehouseStockService warehouseStockService;
    private final StockV2QueryService stockV2QueryService;
    private final StockAdjustmentService stockAdjustmentService;

    public record CountLineViewDto(
            Long id,
            Long countId,
            Long articleId,
            String articleCode,
            String articleName,
            String binLocation,
            Integer systemQuantity, // null en mode aveugle pendant le comptage !
            Integer firstCountQuantity,
            String firstCountedBy,
            boolean secondCountRequired,
            Integer secondCountQuantity,
            String secondCountedBy,
            Integer finalQuantity,
            Integer discrepancyQuantity,
            Double unitCost,
            Double discrepancyValue,
            String decision,
            String decisionReason,
            String imputeUsername,
            String status,
            String note) {
    }

    public StockCount createCampaign(
            Long agencyId, StockCountType type, LocalDate plannedDate,
            Boolean blindCount, Boolean secondCountEnabled, Boolean freezePositions,
            List<Long> articleIds, String scopeDescription, String notes, String actor) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        StockSettings settings = stockV2QueryService.getSettings(effectiveAgencyId);

        StockCount count = new StockCount();
        count.setReference("INV-" + LocalDate.now(ZoneOffset.UTC).getYear() + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        count.setAgencyId(effectiveAgencyId);
        count.setCountType(type != null ? type : StockCountType.FULL);
        count.setPlannedDate(plannedDate != null ? plannedDate : LocalDate.now(ZoneOffset.UTC));
        count.setBlindCount(blindCount != null ? blindCount : Boolean.TRUE.equals(settings.getBlindCountDefault()));
        count.setSecondCountEnabled(secondCountEnabled != null ? secondCountEnabled : Boolean.TRUE.equals(settings.getSecondCountEnabled()));
        count.setFreezePositions(freezePositions != null ? freezePositions : Boolean.TRUE.equals(settings.getFreezeOnCountDefault()));
        count.setScopeDescription(scopeDescription);
        count.setNotes(notes);
        count.setCreatedBy(actor);
        StockCount saved = countRepository.save(count);

        List<Articles> targetArticles;
        if (articleIds != null && !articleIds.isEmpty()) {
            targetArticles = articlesRepository.findAllById(articleIds);
        } else {
            targetArticles = articlesRepository.findByState(State.ENABLED, Pageable.unpaged()).getContent();
        }

        for (Articles article : targetArticles) {
            WarehouseStockPosition pos = warehouseStockService.getOrBuildPositionView(effectiveAgencyId, article);
            StockCountLine line = new StockCountLine();
            line.setStockCount(saved);
            line.setArticleId(article.getId());
            line.setBinLocation(pos.getBinLocation());
            line.setSystemQuantity(pos.getOnHandQuantity() != null ? pos.getOnHandQuantity() : 0);
            line.setUnitCost(article.getPurchasePrice() > 0 ? article.getPurchasePrice() : 0.0);
            line.setStatus(StockCountLineStatus.PENDING);
            saved.getLines().add(line);
        }
        return countRepository.save(saved);
    }

    public StockCount start(Long countId, String actor) {
        StockCount count = countRepository.findByIdForUpdate(countId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne d'inventaire introuvable : " + countId));
        requireCountAgency(count);
        count.start(actor);

        List<StockCountLine> lines = lineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(countId);
        // Refresh system snapshot at start and freeze targeted positions in ascending articleId order
        List<StockCountLine> sortedByArticle = lines.stream()
                .sorted(Comparator.comparing(StockCountLine::getArticleId))
                .toList();
        for (StockCountLine line : sortedByArticle) {
            WarehouseStockPosition pos = warehouseStockService.lockOrCreatePosition(count.getAgencyId(), line.getArticleId());
            line.setSystemQuantity(pos.getOnHandQuantity() != null ? pos.getOnHandQuantity() : 0);
            line.setBinLocation(pos.getBinLocation());
            if (Boolean.TRUE.equals(count.getFreezePositions())) {
                pos.setFrozenByCountId(count.getId());
                pos.recomputeStockState();
                positionRepository.save(pos);
            }
        }
        lineRepository.saveAll(lines);
        return countRepository.save(count);
    }

    public StockCountLine recordCount(Long countId, Long lineId, int round, int countedQty, String note, String actor) {
        if (countedQty < 0) {
            throw new CustomValidationException("La quantité comptée ne peut pas être négative.");
        }
        StockCount count = countRepository.findById(countId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne d'inventaire introuvable : " + countId));
        requireCountAgency(count);
        if (count.getStatus() != StockCountStatus.COUNTING && count.getStatus() != StockCountStatus.REVIEW) {
            throw new CustomValidationException("Le comptage n'est pas ouvert pour cette campagne.");
        }
        StockCountLine line = lineRepository.findByIdAndStockCountId(lineId, countId)
                .orElseThrow(() -> new ResourceNotFoundException("Ligne d'inventaire introuvable : " + lineId));
        if (round == 2 && actor != null && actor.equals(line.getFirstCountedBy())) {
            // Note: allowed if single storekeeper, or flagged; we record secondCountedBy faithfully
        }
        // Stock théorique relevé au moment du comptage : les mouvements faits avant (ou pendant un comptage
        // non gelé) sont ainsi exclus de l'écart, qui reste juste quand il est appliqué au stock du jour.
        WarehouseStockPosition pos = warehouseStockService.getPositionView(count.getAgencyId(), line.getArticleId());
        line.setSystemQuantity(pos.getOnHandQuantity() != null ? pos.getOnHandQuantity() : 0);
        line.recordCount(round, countedQty, actor, note);
        return lineRepository.save(line);
    }

    public StockCount finishCounting(Long countId) {
        StockCount count = countRepository.findByIdForUpdate(countId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne d'inventaire introuvable : " + countId));
        requireCountAgency(count);
        StockSettings settings = stockV2QueryService.getSettings(count.getAgencyId());
        int tolQty = settings.getToleranceQty() != null ? settings.getToleranceQty() : 1;
        double tolPct = settings.getTolerancePercent() != null ? settings.getTolerancePercent() : 2.0;
        double tolAmt = settings.getToleranceAmount() != null ? settings.getToleranceAmount() : 5000.0;

        List<StockCountLine> lines = lineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(countId);
        for (StockCountLine line : lines) {
            if (line.getFinalQuantity() == null) {
                throw new CustomValidationException("Toutes les lignes doivent être comptées avant de clôturer le comptage.");
            }
            if (Boolean.TRUE.equals(count.getSecondCountEnabled())
                    && line.getSecondCountQuantity() == null
                    && line.exceedsTolerance(tolQty, tolPct, tolAmt)) {
                line.setSecondCountRequired(true);
                line.setStatus(StockCountLineStatus.RECOUNT_REQUIRED);
            }
        }
        lineRepository.saveAll(lines);
        count.finishCounting();
        return countRepository.save(count);
    }

    public StockCountLine decideLine(Long countId, Long lineId, StockCountDecision decision, String reason, String imputeUsername) {
        StockCount count = countRepository.findById(countId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne d'inventaire introuvable : " + countId));
        requireCountAgency(count);
        if (count.getStatus() != StockCountStatus.REVIEW) {
            throw new CustomValidationException("Les décisions ne peuvent être saisies qu'en phase de revue.");
        }
        StockCountLine line = lineRepository.findByIdAndStockCountId(lineId, countId)
                .orElseThrow(() -> new ResourceNotFoundException("Ligne d'inventaire introuvable : " + lineId));
        if (decision == null) {
            throw new CustomValidationException("La décision est obligatoire.");
        }
        if (reason == null || reason.isBlank()) {
            throw new CustomValidationException("Le motif de la décision est obligatoire.");
        }
        if (decision == StockCountDecision.IMPUTE_STOREKEEPER && (imputeUsername == null || imputeUsername.isBlank())) {
            throw new CustomValidationException("Indiquez le magasinier à qui l'écart est imputé.");
        }
        line.setDecision(decision);
        line.setDecisionReason(reason.trim());
        line.setImputeUsername(imputeUsername);
        line.setStatus(decision == StockCountDecision.RECOUNT
                ? StockCountLineStatus.RECOUNT_REQUIRED
                : StockCountLineStatus.DECIDED);
        if (decision == StockCountDecision.RECOUNT) {
            line.setSecondCountRequired(true);
        }
        return lineRepository.save(line);
    }

    public StockCount submit(Long countId, String actor) {
        StockCount count = countRepository.findByIdForUpdate(countId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne d'inventaire introuvable : " + countId));
        requireCountAgency(count);
        assertDecisionsComplete(count, lineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(countId));
        count.submit(actor);
        return countRepository.save(count);
    }

    public StockCount approveAndPost(Long countId, String actor) {
        StockCount count = countRepository.findByIdForUpdate(countId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne d'inventaire introuvable : " + countId));
        requireCountAgency(count);
        if (count.getStatus() == StockCountStatus.POSTED) {
            return count;
        }
        List<StockCountLine> lines = lineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(countId);
        assertDecisionsComplete(count, lines);
        count.approve(actor);

        // Unfreeze positions FIRST so the adjustment can post cleanly
        unfreezePositions(count.getAgencyId(), count.getId());

        List<Map<String, Object>> adjustmentLines = new ArrayList<>();
        for (StockCountLine line : lines) {
            if (line.getDiscrepancyQuantity() != null && line.getDiscrepancyQuantity() != 0) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("articleId", line.getArticleId());
                m.put("quantityDelta", line.getDiscrepancyQuantity());
                m.put("unitCost", line.getUnitCost());
                m.put("imputeUsername", line.getDecision() == StockCountDecision.IMPUTE_STOREKEEPER
                        ? line.getImputeUsername() : null);
                m.put("notes", line.getDecisionReason());
                adjustmentLines.add(m);
            }
            line.setStatus(StockCountLineStatus.POSTED);
        }
        lineRepository.saveAll(lines);

        if (!adjustmentLines.isEmpty()) {
            StockAdjustment adj = stockAdjustmentService.createAdjustment(
                    count.getAgencyId(),
                    "INVENTORY_GAP",
                    StockAdjustmentOrigin.STOCK_COUNT,
                    count.getId(),
                    "Écarts d'inventaire " + count.getReference(),
                    adjustmentLines,
                    count.getSubmittedBy() != null ? count.getSubmittedBy() : actor);
            stockAdjustmentService.submit(adj.getId(), count.getSubmittedBy() != null ? count.getSubmittedBy() : actor);
            stockAdjustmentService.approveAndPost(adj.getId(), actor);
        }

        count.markPosted(actor);
        return countRepository.save(count);
    }

    /**
     * Un écart ne passe en stock que s'il est décidé : une ligne à recompter bloque la campagne,
     * et un écart hors tolérance exige une décision (accepter ou imputer) après le dernier comptage.
     */
    private void assertDecisionsComplete(StockCount count, List<StockCountLine> lines) {
        StockSettings settings = stockV2QueryService.getSettings(count.getAgencyId());
        int tolQty = settings.getToleranceQty() != null ? settings.getToleranceQty() : 1;
        double tolPct = settings.getTolerancePercent() != null ? settings.getTolerancePercent() : 2.0;
        double tolAmt = settings.getToleranceAmount() != null ? settings.getToleranceAmount() : 5000.0;
        long toRecount = lines.stream().filter(l -> l.getStatus() == StockCountLineStatus.RECOUNT_REQUIRED).count();
        if (toRecount > 0) {
            throw new CustomValidationException(toRecount + " ligne(s) sont à recompter avant de poursuivre.");
        }
        long undecided = lines.stream()
                .filter(l -> l.exceedsTolerance(tolQty, tolPct, tolAmt))
                .filter(l -> l.getDecision() == null || l.getDecision() == StockCountDecision.RECOUNT)
                .count();
        if (undecided > 0) {
            throw new CustomValidationException(undecided
                    + " écart(s) hors tolérance attendent une décision (accepter ou imputer).");
        }
    }

    public StockCount cancel(Long countId, String actor) {
        StockCount count = countRepository.findByIdForUpdate(countId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne d'inventaire introuvable : " + countId));
        requireCountAgency(count);
        unfreezePositions(count.getAgencyId(), count.getId());
        count.cancel(actor);
        return countRepository.save(count);
    }

    /**
     * Le stock théorique et l'ajustement suivent l'agence de travail : écrire depuis une autre agence
     * relèverait et corrigerait le stock de la mauvaise.
     */
    private void requireCountAgency(StockCount count) {
        Long workingAgencyId = AgencyContext.getCurrentAgencyId();
        if (workingAgencyId != null && !workingAgencyId.equals(count.getAgencyId())) {
            throw new CustomValidationException("Cet inventaire appartient à une autre agence. "
                    + "Choisissez-la comme agence de travail avant de continuer.");
        }
    }

    private void unfreezePositions(Long agencyId, Long countId) {
        List<WarehouseStockPosition> frozen = positionRepository.findByAgencyIdAndFrozenByCountId(agencyId, countId);
        for (WarehouseStockPosition pos : frozen) {
            pos.setFrozenByCountId(null);
            pos.recomputeStockState();
        }
        positionRepository.saveAll(frozen);
    }

    @Transactional(readOnly = true)
    public Page<StockCount> search(Long agencyId, StockCountStatus status, StockCountType type,
                                   LocalDate from, LocalDate to, Pageable pageable) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        return countRepository.search(effectiveAgencyId, status, type, from, to, pageable);
    }

    @Transactional(readOnly = true)
    public Page<CountLineViewDto> getLines(Long countId, StockCountLineStatus status, String bin, Pageable pageable) {
        StockCount count = countRepository.findById(countId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne d'inventaire introuvable : " + countId));
        boolean hideSystem = Boolean.TRUE.equals(count.getBlindCount())
                && (count.getStatus() == StockCountStatus.PLANNED || count.getStatus() == StockCountStatus.COUNTING);
        Page<StockCountLine> page = lineRepository.searchLines(countId, status, bin, pageable);
        return mapLinePage(page, hideSystem);
    }

    @Transactional(readOnly = true)
    public Page<CountLineViewDto> getDiscrepancies(Long countId, Pageable pageable) {
        Page<StockCountLine> page = lineRepository.findDiscrepancies(countId, pageable);
        return mapLinePage(page, false);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSummary(Long countId) {
        long total = lineRepository.countByStockCountId(countId);
        long pending = lineRepository.countByStockCountIdAndStatus(countId, StockCountLineStatus.PENDING);
        long exact = lineRepository.countExactLines(countId);
        double netVal = Optional.ofNullable(lineRepository.sumNetDiscrepancyValue(countId)).orElse(0.0);
        double absVal = Optional.ofNullable(lineRepository.sumAbsDiscrepancyValue(countId)).orElse(0.0);
        double accuracy = total > 0 ? (exact * 100.0 / total) : 100.0;
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("totalLines", total);
        map.put("pendingLines", pending);
        map.put("countedLines", total - pending);
        map.put("exactLines", exact);
        map.put("accuracyPercent", Math.round(accuracy * 10.0) / 10.0);
        map.put("netDiscrepancyValue", netVal);
        map.put("absDiscrepancyValue", absVal);
        return map;
    }

    private Page<CountLineViewDto> mapLinePage(Page<StockCountLine> page, boolean hideSystem) {
        List<Long> articleIds = page.getContent().stream().map(StockCountLine::getArticleId).distinct().toList();
        Map<Long, Articles> articlesById = articlesRepository.findAllById(articleIds).stream()
                .collect(Collectors.toMap(Articles::getId, Function.identity()));
        List<CountLineViewDto> rows = page.getContent().stream().map(l -> {
            Articles a = articlesById.get(l.getArticleId());
            return new CountLineViewDto(
                    l.getId(),
                    l.getStockCount().getId(),
                    l.getArticleId(),
                    a != null ? a.getCode() : null,
                    a != null ? a.getCommercialName() : "Article #" + l.getArticleId(),
                    l.getBinLocation(),
                    hideSystem ? null : l.getSystemQuantity(),
                    l.getFirstCountQuantity(),
                    l.getFirstCountedBy(),
                    Boolean.TRUE.equals(l.getSecondCountRequired()),
                    l.getSecondCountQuantity(),
                    l.getSecondCountedBy(),
                    l.getFinalQuantity(),
                    hideSystem ? null : l.getDiscrepancyQuantity(),
                    hideSystem ? null : l.getUnitCost(),
                    hideSystem ? null : l.getDiscrepancyValue(),
                    l.getDecision() != null ? l.getDecision().name() : null,
                    l.getDecisionReason(),
                    l.getImputeUsername(),
                    l.getStatus().name(),
                    l.getNote());
        }).toList();
        return new PageImpl<>(rows, page.getPageable(), page.getTotalElements());
    }
}
