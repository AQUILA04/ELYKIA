package com.optimize.elykia.payroll.infrastructure.persistence;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import com.optimize.elykia.payroll.domain.PayrollPayslip;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayrollPayslipRepository extends JpaRepository<PayrollPayslip, Long> {

    List<PayrollPayslip> findByPayrollRunIdOrderByStaffFullNameAsc(Long payrollRunId);

    List<PayrollPayslip> findByStaffMemberIdOrderByPayrollMonthDesc(Long staffMemberId);

    Optional<PayrollPayslip> findByAuthenticityCodeIgnoreCase(String authenticityCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PayrollPayslip p WHERE p.id = :id")
    Optional<PayrollPayslip> lockById(@Param("id") Long id);
}
