package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollPayslip;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayrollPayslipRepository extends JpaRepository<PayrollPayslip, Long> {

    List<PayrollPayslip> findByPayrollRunIdOrderByStaffFullNameAsc(Long payrollRunId);

    List<PayrollPayslip> findByStaffMemberIdOrderByPayrollMonthDesc(Long staffMemberId);

    Optional<PayrollPayslip> findByAuthenticityCodeIgnoreCase(String authenticityCode);
}
