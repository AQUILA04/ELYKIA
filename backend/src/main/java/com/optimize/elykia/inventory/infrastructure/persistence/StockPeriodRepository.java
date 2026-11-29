package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.StockPeriod;
import com.optimize.elykia.inventory.domain.StockPeriodStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StockPeriodRepository extends JpaRepository<StockPeriod, Long> {

    Optional<StockPeriod> findByAgencyIdAndPeriodYearAndPeriodMonth(Long agencyId, int periodYear, int periodMonth);

    @Query("""
            SELECT p FROM StockPeriod p
            WHERE (:agencyId IS NULL OR p.agencyId = :agencyId)
            ORDER BY p.periodYear DESC, p.periodMonth DESC
            """)
    Page<StockPeriod> search(@Param("agencyId") Long agencyId, Pageable pageable);

    boolean existsByAgencyIdAndPeriodYearAndPeriodMonthAndStatus(
            Long agencyId, int periodYear, int periodMonth, StockPeriodStatus status);
}
