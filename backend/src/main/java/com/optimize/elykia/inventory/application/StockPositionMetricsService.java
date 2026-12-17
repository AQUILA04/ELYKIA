package com.optimize.elykia.inventory.application;

import com.optimize.elykia.inventory.domain.WarehouseStockPosition;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockLedgerEntryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockPositionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Données calculées des positions magasin (plan §10.5) : sorties moyennes par jour sur 30 jours,
 * date de la dernière sortie, couverture en jours et état du stock. Recalculées chaque nuit et au
 * démarrage, pour que tri, filtres et suggestions de réapprovisionnement se fassent en SQL.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StockPositionMetricsService {

    static final int WINDOW_DAYS = 30;

    private final WarehouseStockPositionRepository positionRepository;
    private final WarehouseStockLedgerEntryRepository ledgerRepository;
    private final ArticlesRepository articlesRepository;
    private ArticleWarehouseReservationBook reservationBook;

    @org.springframework.beans.factory.annotation.Autowired
    public void setReservationBook(ArticleWarehouseReservationBook reservationBook) {
        this.reservationBook = reservationBook;
    }

    /** @return nombre de positions recalculées */
    @Transactional
    public int recomputeAll() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Map<String, Integer> consumption = new HashMap<>();
        for (Object[] row : ledgerRepository.sumConsumptionSince(now.minusDays(WINDOW_DAYS))) {
            consumption.put(key(row[0], row[1]), row[2] != null ? ((Number) row[2]).intValue() : 0);
        }
        Map<String, LocalDateTime> lastOut = new HashMap<>();
        for (Object[] row : ledgerRepository.findLastConsumptionByPosition()) {
            lastOut.put(key(row[0], row[1]), (LocalDateTime) row[2]);
        }
        List<WarehouseStockPosition> positions = positionRepository.findAll();
        for (WarehouseStockPosition pos : positions) {
            String k = key(pos.getAgencyId(), pos.getArticleId());
            pos.setAvgDailyOut30d(consumption.getOrDefault(k, 0) / (double) WINDOW_DAYS);
            LocalDateTime last = lastOut.get(k);
            if (last != null && (pos.getLastOutAt() == null || last.isAfter(pos.getLastOutAt()))) {
                pos.setLastOutAt(last);
            }
            pos.recomputeStockState();
        }
        positionRepository.saveAll(positions);
        // Projection historique (somme des agences) remise d'aplomb au passage
        articlesRepository.refreshAllStockProjections();
        if (reservationBook != null) {
            reservationBook.syncAll();
        }
        return positions.size();
    }

    private static String key(Object agencyId, Object articleId) {
        return agencyId + ":" + articleId;
    }
}
