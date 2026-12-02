package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceSessionRemittance;
import com.optimize.elykia.finance.domain.RemittanceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FinanceSessionRemittanceRepository extends JpaRepository<FinanceSessionRemittance, Long> {

    Optional<FinanceSessionRemittance> findBySessionId(Long sessionId);

    List<FinanceSessionRemittance> findByAgencyIdAndStatusOrderByBusinessDateAscIdAsc(
            Long agencyId, RemittanceStatus status);

    long countByAgencyIdAndStatusAndBusinessDate(Long agencyId, RemittanceStatus status, LocalDate businessDate);

    long countByAgencyIdAndStatus(Long agencyId, RemittanceStatus status);

    @Query("""
            select coalesce(sum(r.recountedCash), 0) from FinanceSessionRemittance r
            where r.agencyId = :agencyId
              and r.status = :status
              and r.businessDate between :start and :end
            """)
    BigDecimal sumRecountedCashBetween(
            @Param("agencyId") Long agencyId,
            @Param("status") RemittanceStatus status,
            @Param("start") LocalDate start,
            @Param("end") LocalDate end);
}
