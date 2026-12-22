package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.StockValuationSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StockValuationSnapshotRepository extends JpaRepository<StockValuationSnapshot, Long> {

    List<StockValuationSnapshot> findByPeriodIdOrderByArticleIdAsc(Long periodId);

    /** Bulk delete exécuté immédiatement (évite l'inversion insert/delete au flush qui violait uq_stock_val_snap_period_article). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from StockValuationSnapshot s where s.periodId = :periodId")
    void deleteByPeriodId(@Param("periodId") Long periodId);
}
