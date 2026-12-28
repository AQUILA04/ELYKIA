package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.tontine.domain.TontineStock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * @deprecated Remplacé par {@code com.optimize.elykia.commercialstock.infrastructure.persistence.CommercialStockPositionRepository}.
 */
@Deprecated(since = "2.16.0", forRemoval = true)
public interface TontineStockRepository extends GenericRepository<TontineStock, Long> {
    Optional<TontineStock> findByArticleIdAndCommercialAndYear(Long articleId, String commercial, Integer year);

    List<TontineStock> findByCommercialAndYear(String commercial, Integer year);
    
    Page<TontineStock> findByCommercial(String commercial, Pageable pageable);

    // Pour l'année courante - Trié par commercial pour un affichage groupé cohérent
    Page<TontineStock> findByCommercialAndYearOrderByCommercialAscIdAsc(String commercial, Integer year, Pageable pageable);
    
    // Pour l'historique (tout sauf année courante) - Trié par commercial et année
    Page<TontineStock> findByCommercialAndYearNotOrderByYearDesc(String commercial, Integer year, Pageable pageable);

    // Pour admin/manager sans filtre commercial - Trié par commercial
    Page<TontineStock> findByYearOrderByCommercialAscIdAsc(Integer year, Pageable pageable);
    
    // Pour admin/manager historique sans filtre - Trié par commercial et année
    Page<TontineStock> findByYearNotOrderByCommercialAscYearDesc(Integer year, Pageable pageable);

    default TontineStock getArticleForCommercial(Long articleId, String commercial) {
        return findByArticleIdAndCommercialAndYear(articleId, commercial, LocalDate.now().getYear()).orElse(null);
    }

    List<TontineStock> findByArticleIdAndYearAndAvailableQuantityGreaterThan(
            Long articleId, Integer year, Integer availableQuantity);
}
