package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.StockValuationSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockValuationSnapshotRepository extends JpaRepository<StockValuationSnapshot, Long> {

    List<StockValuationSnapshot> findByPeriodIdOrderByArticleIdAsc(Long periodId);

    void deleteByPeriodId(Long periodId);
}
