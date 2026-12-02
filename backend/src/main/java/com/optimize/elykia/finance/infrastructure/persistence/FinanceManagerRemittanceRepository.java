package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceManagerRemittance;
import com.optimize.elykia.finance.domain.RemittanceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface FinanceManagerRemittanceRepository extends JpaRepository<FinanceManagerRemittance, Long> {

    Page<FinanceManagerRemittance> findByAgencyId(Long agencyId, Pageable pageable);

    boolean existsByAgencyIdAndStatus(Long agencyId, RemittanceStatus status);

    boolean existsByAgencyIdAndStatusAndPeriodStartLessThanEqualAndPeriodEndGreaterThanEqual(
            Long agencyId, RemittanceStatus status, LocalDate date, LocalDate sameDate);

    long countByAgencyIdAndStatus(Long agencyId, RemittanceStatus status);

    @Query("""
            select count(r) from FinanceManagerRemittance r
            where r.agencyId = :agencyId
              and r.periodStart <= :end
              and r.periodEnd >= :start
            """)
    long countOverlapping(
            @Param("agencyId") Long agencyId,
            @Param("start") LocalDate start,
            @Param("end") LocalDate end);

    @Query("""
            select count(r) from FinanceManagerRemittance r
            where r.agencyId = :agencyId
              and r.status = :status
              and r.periodStart <= :end
              and r.periodEnd >= :start
            """)
    long countOverlappingStatus(
            @Param("agencyId") Long agencyId,
            @Param("status") RemittanceStatus status,
            @Param("start") LocalDate start,
            @Param("end") LocalDate end);
}
