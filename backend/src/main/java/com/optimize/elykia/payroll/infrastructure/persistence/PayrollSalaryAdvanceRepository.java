package com.optimize.elykia.payroll.infrastructure.persistence;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import com.optimize.elykia.payroll.domain.PayrollAdvanceStatus;
import com.optimize.elykia.payroll.domain.PayrollSalaryAdvance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayrollSalaryAdvanceRepository extends JpaRepository<PayrollSalaryAdvance, Long> {

    List<PayrollSalaryAdvance> findByStaffMemberIdAndPayrollMonthAndStatusIn(
            Long staffMemberId, String payrollMonth, List<PayrollAdvanceStatus> statuses);

    List<PayrollSalaryAdvance> findByPayrollMonthOrderByIdDesc(String payrollMonth);

    List<PayrollSalaryAdvance> findByAgencyIdAndPayrollMonthOrderByIdDesc(Long agencyId, String payrollMonth);

    List<PayrollSalaryAdvance> findByStaffMemberIdOrderByIdDesc(Long staffMemberId);

    Optional<PayrollSalaryAdvance> findByStaffMemberIdAndClientRequestId(Long staffMemberId, String clientRequestId);

    /** Avances encore à retenir jusqu'au mois donné inclus (reports des mois précédents compris). */
    List<PayrollSalaryAdvance> findByStaffMemberIdAndPayrollMonthLessThanEqualAndStatusInOrderByPayrollMonthAscIdAsc(
            Long staffMemberId, String payrollMonth, List<PayrollAdvanceStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM PayrollSalaryAdvance a WHERE a.id = :id")
    Optional<PayrollSalaryAdvance> lockById(@Param("id") Long id);

    /** Encours des avances (statuts donnés), filtre agence optionnel. */
    @Query("""
            SELECT a FROM PayrollSalaryAdvance a
            WHERE a.status IN :statuses
              AND (:agencyId IS NULL OR a.agencyId = :agencyId)
            """)
    List<PayrollSalaryAdvance> findOutstanding(
            @Param("statuses") java.util.Collection<PayrollAdvanceStatus> statuses,
            @Param("agencyId") Long agencyId);
}
