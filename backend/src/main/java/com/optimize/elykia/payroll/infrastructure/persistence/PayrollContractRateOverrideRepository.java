package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollContractRateOverride;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface PayrollContractRateOverrideRepository extends JpaRepository<PayrollContractRateOverride, Long> {

    List<PayrollContractRateOverride> findByStaffContractIdAndStateOrderByEffectiveFromDesc(
            Long staffContractId, com.optimize.common.entities.enums.State state);

    @Query("""
            SELECT o FROM PayrollContractRateOverride o
            WHERE o.staffContractId = :contractId
              AND o.state = com.optimize.common.entities.enums.State.ENABLED
              AND o.effectiveFrom <= :onDate
              AND (o.effectiveTo IS NULL OR o.effectiveTo >= :onDate)
            ORDER BY o.effectiveFrom DESC
            """)
    List<PayrollContractRateOverride> findActiveOverrides(
            @Param("contractId") Long contractId,
            @Param("onDate") LocalDate onDate);
}
