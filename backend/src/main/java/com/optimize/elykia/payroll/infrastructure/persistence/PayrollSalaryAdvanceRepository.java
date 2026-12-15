package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollAdvanceStatus;
import com.optimize.elykia.payroll.domain.PayrollSalaryAdvance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PayrollSalaryAdvanceRepository extends JpaRepository<PayrollSalaryAdvance, Long> {

    List<PayrollSalaryAdvance> findByStaffMemberIdAndPayrollMonthAndStatusIn(
            Long staffMemberId, String payrollMonth, List<PayrollAdvanceStatus> statuses);

    List<PayrollSalaryAdvance> findByPayrollMonthOrderByIdDesc(String payrollMonth);

    List<PayrollSalaryAdvance> findByAgencyIdAndPayrollMonthOrderByIdDesc(Long agencyId, String payrollMonth);

    List<PayrollSalaryAdvance> findByStaffMemberIdOrderByIdDesc(Long staffMemberId);
}
