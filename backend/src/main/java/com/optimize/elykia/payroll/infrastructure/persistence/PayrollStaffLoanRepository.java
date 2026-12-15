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
}
