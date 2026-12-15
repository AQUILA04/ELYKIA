package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayrollRunRepository extends JpaRepository<PayrollRun, Long> {

    Optional<PayrollRun> findByAgencyIdAndPayrollMonth(Long agencyId, String payrollMonth);

    List<PayrollRun> findByAgencyIdOrderByPayrollMonthDesc(Long agencyId);

    List<PayrollRun> findAllByOrderByPayrollMonthDescIdDesc();
}
