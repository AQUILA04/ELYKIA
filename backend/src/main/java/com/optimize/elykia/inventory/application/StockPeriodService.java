package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Service de clôture mensuelle du stock magasin et génération des instantanés de valorisation FIFO (Lot 6, §6.12).
 */
@Service
@Transactional
@RequiredArgsConstructor
public class StockPeriodService {

    private final StockPeriodRepository periodRepository;
    private final StockValuationSnapshotRepository snapshotRepository;
    private final WarehouseStockPositionRepository positionRepository;
    private final ArticleStockLotRepository lotRepository;
    private final StockAdjustmentRepository adjustmentRepository;
    private final StockCountRepository countRepository;
    private final WarehouseStockService warehouseStockService;

    public StockPeriod ensureCurrentPeriod(Long agencyId) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        LocalDate now = LocalDate.now(ZoneOffset.UTC);
        return periodRepository.findByAgencyIdAndPeriodYearAndPeriodMonth(
                        effectiveAgencyId, now.getYear(), now.getMonthValue())
                .orElseGet(() -> {
                    StockPeriod p = new StockPeriod();
                    p.setAgencyId(effectiveAgencyId);
                    p.setPeriodYear(now.getYear());
                    p.setPeriodMonth(now.getMonthValue());
                    p.setStatus(StockPeriodStatus.OPEN);
                    return periodRepository.save(p);
                });
    }

    @Transactional(readOnly = true)
    public Page<StockPeriod> search(Long agencyId, Pageable pageable) {
        Long effectiveAgencyId = warehouseStockService.resolveAgencyId(agencyId);
        return periodRepository.search(effectiveAgencyId, pageable);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getClosingChecklist(Long periodId) {
        StockPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new ResourceNotFoundException("Période introuvable : " + periodId));
        long pendingAdjustments = adjustmentRepository.countByAgencyIdAndStatus(
                period.getAgencyId(), StockAdjustmentStatus.SUBMITTED);
        long openCounts = countRepository.countByAgencyIdAndStatus(
                period.getAgencyId(), StockCountStatus.COUNTING)
                + countRepository.countByAgencyIdAndStatus(period.getAgencyId(), StockCountStatus.REVIEW);

        List<Map<String, Object>> checks = new ArrayList<>();
        checks.add(checkItem("PENDING_ADJUSTMENTS", "Ajustements en attente d'approbation",
                pendingAdjustments == 0, pendingAdjustments));
        checks.add(checkItem("OPEN_COUNTS", "Campagnes d'inventaire en cours",
                openCounts == 0, openCounts));
        return checks;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getProvisionalValuation(Long periodId) {
        StockPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new ResourceNotFoundException("Période introuvable : " + periodId));
        if (period.getStatus() == StockPeriodStatus.CLOSED) {
            List<StockValuationSnapshot> snaps = snapshotRepository.findByPeriodIdOrderByArticleIdAsc(periodId);
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("frozen", true);
            map.put("totalValuation", period.getTotalValuation());
            map.put("totalArticles", period.getTotalArticles());
            map.put("snapshots", snaps);
            return map;
        }
        List<WarehouseStockPosition> positions = positionRepository.findByAgencyId(period.getAgencyId());
        double totalVal = 0.0;
        for (WarehouseStockPosition pos : positions) {
            Double val = lotRepository.sumRemainingValuationByArticleAndAgency(
                    pos.getArticleId(), period.getAgencyId(), ArticleStockLotStatus.OPEN);
            totalVal += (val != null ? val : 0.0);
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("frozen", false);
        map.put("totalValuation", totalVal);
        map.put("totalArticles", positions.size());
        return map;
    }

    public StockPeriod startClosing(Long periodId, String actor) {
        StockPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new ResourceNotFoundException("Période introuvable : " + periodId));
        period.startClosing(actor);
        return periodRepository.save(period);
    }

    public StockPeriod close(Long periodId, String actor) {
        StockPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new ResourceNotFoundException("Période introuvable : " + periodId));
        if (period.getStatus() == StockPeriodStatus.CLOSED) {
            return period;
        }
        snapshotRepository.deleteByPeriodId(periodId);
        List<WarehouseStockPosition> positions = positionRepository.findByAgencyId(period.getAgencyId());
        double totalValuation = 0.0;
        List<StockValuationSnapshot> snapshots = new ArrayList<>();
        for (WarehouseStockPosition pos : positions) {
            Double val = lotRepository.sumRemainingValuationByArticleAndAgency(
                    pos.getArticleId(), period.getAgencyId(), ArticleStockLotStatus.OPEN);
            double fifoVal = val != null ? val : 0.0;
            totalValuation += fifoVal;

            StockValuationSnapshot snap = new StockValuationSnapshot();
            snap.setPeriodId(periodId);
            snap.setAgencyId(period.getAgencyId());
            snap.setArticleId(pos.getArticleId());
            snap.setOnHandQuantity(pos.getOnHandQuantity() != null ? pos.getOnHandQuantity() : 0);
            snap.setReservedQuantity(pos.getReservedQuantity() != null ? pos.getReservedQuantity() : 0);
            snap.setInTransitQuantity(pos.getInTransitQuantity() != null ? pos.getInTransitQuantity() : 0);
            snap.setQuarantineQuantity(pos.getQuarantineQuantity() != null ? pos.getQuarantineQuantity() : 0);
            snap.setFifoValuation(fifoVal);
            snapshots.add(snap);
        }
        snapshotRepository.saveAll(snapshots);
        period.close(actor, totalValuation, positions.size());
        return periodRepository.save(period);
    }

    public StockPeriod reopen(Long periodId, String reason, String actor) {
        StockPeriod period = periodRepository.findById(periodId)
                .orElseThrow(() -> new ResourceNotFoundException("Période introuvable : " + periodId));
        period.reopen(actor, reason);
        return periodRepository.save(period);
    }

    private Map<String, Object> checkItem(String code, String label, boolean ok, long count) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("code", code);
        item.put("label", label);
        item.put("ok", ok);
        item.put("blockingCount", count);
        return item;
    }
}
