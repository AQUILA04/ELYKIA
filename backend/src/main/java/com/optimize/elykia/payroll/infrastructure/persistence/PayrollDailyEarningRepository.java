package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PayrollDailyEarningRepository extends JpaRepository<PayrollDailyEarning, Long> {

    Optional<PayrollDailyEarning> findByStaffMemberIdAndBusinessDate(Long staffMemberId, LocalDate businessDate);

    List<PayrollDailyEarning> findByStaffMemberIdAndBusinessDateBetweenOrderByBusinessDateAsc(
            Long staffMemberId, LocalDate from, LocalDate to);

    List<PayrollDailyEarning> findByAgencyIdAndBusinessDateBetweenOrderByBusinessDateDesc(
            Long agencyId, LocalDate from, LocalDate to);

    List<PayrollDailyEarning> findByAgencyIdAndBusinessDate(Long agencyId, LocalDate businessDate);

    List<PayrollDailyEarning> findByBusinessDateBetweenOrderByBusinessDateDesc(LocalDate from, LocalDate to);

    List<PayrollDailyEarning> findByStaffMemberIdAndBusinessDateLessThanEqualOrderByBusinessDateAsc(
            Long staffMemberId, LocalDate to);

    /** Journées récentes, plus toute journée qui a encore une part en attente de versement. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT DISTINCT e FROM PayrollDailyEarning e LEFT JOIN e.lines l
            WHERE e.staffMemberId = :staffMemberId
              AND (e.businessDate >= :from OR l.pendingAmount > 0)
            """)
    List<PayrollDailyEarning> findForPendingRefresh(
            @org.springframework.data.repository.query.Param("staffMemberId") Long staffMemberId,
            @org.springframework.data.repository.query.Param("from") LocalDate from);

    /** Coût variable agrégé par commercial : [commercialUsername, nombre de jours, somme netVariable]. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT e.commercialUsername, COUNT(e), COALESCE(SUM(e.netVariable), 0)
            FROM PayrollDailyEarning e
            WHERE e.businessDate BETWEEN :from AND :to
              AND e.commercialUsername IS NOT NULL
              AND (:agencyId IS NULL OR e.agencyId = :agencyId)
            GROUP BY e.commercialUsername
            """)
    List<Object[]> sumVariableByCommercial(
            @org.springframework.data.repository.query.Param("from") LocalDate from,
            @org.springframework.data.repository.query.Param("to") LocalDate to,
            @org.springframework.data.repository.query.Param("agencyId") Long agencyId);
}
