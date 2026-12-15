package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollRoleScale;
import com.optimize.elykia.payroll.domain.PayrollScaleStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface PayrollRoleScaleRepository extends JpaRepository<PayrollRoleScale, Long> {

    boolean existsByCodeIgnoreCase(String code);

    List<PayrollRoleScale> findByJobRoleCodeOrderByEffectiveFromDesc(String jobRoleCode);

    @Query("""
            SELECT s FROM PayrollRoleScale s
            WHERE s.state <> com.optimize.common.entities.enums.State.DELETED
              AND (:agencyId IS NULL OR s.agencyId IS NULL OR s.agencyId = :agencyId)
              AND (:jobRoleCode IS NULL OR s.jobRoleCode = :jobRoleCode)
              AND (:status IS NULL OR s.status = :status)
            ORDER BY s.effectiveFrom DESC, s.id DESC
            """)
    List<PayrollRoleScale> search(
            @Param("agencyId") Long agencyId,
            @Param("jobRoleCode") String jobRoleCode,
            @Param("status") PayrollScaleStatus status);

    @Query("""
            SELECT s FROM PayrollRoleScale s
            WHERE s.status = com.optimize.elykia.payroll.domain.PayrollScaleStatus.ACTIVE
              AND s.state = com.optimize.common.entities.enums.State.ENABLED
              AND s.jobRoleCode = :jobRoleCode
              AND (s.agencyId = :agencyId OR s.agencyId IS NULL)
              AND s.effectiveFrom <= :onDate
              AND (s.effectiveTo IS NULL OR s.effectiveTo >= :onDate)
            ORDER BY CASE WHEN s.agencyId IS NOT NULL THEN 0 ELSE 1 END, s.effectiveFrom DESC, s.id DESC
            """)
    List<PayrollRoleScale> findApplicableScales(
            @Param("jobRoleCode") String jobRoleCode,
            @Param("agencyId") Long agencyId,
            @Param("onDate") LocalDate onDate);
}
