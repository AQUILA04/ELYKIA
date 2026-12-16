package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollLoanStatus;
import com.optimize.elykia.payroll.domain.PayrollStaffLoan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PayrollStaffLoanRepository extends JpaRepository<PayrollStaffLoan, Long> {

    List<PayrollStaffLoan> findByStaffMemberIdAndStatusOrderByIdDesc(Long staffMemberId, PayrollLoanStatus status);

    List<PayrollStaffLoan> findByAgencyIdOrderByIdDesc(Long agencyId);

    List<PayrollStaffLoan> findByStaffMemberIdOrderByIdDesc(Long staffMemberId);

    List<PayrollStaffLoan> findTop500ByOrderByIdDesc();

    /** Prêts d'un statut donné, filtre agence optionnel. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT l FROM PayrollStaffLoan l
            WHERE l.status = :status
              AND (:agencyId IS NULL OR l.agencyId = :agencyId)
            """)
    List<PayrollStaffLoan> findByStatusAndAgency(
            @org.springframework.data.repository.query.Param("status") PayrollLoanStatus status,
            @org.springframework.data.repository.query.Param("agencyId") Long agencyId);
}
