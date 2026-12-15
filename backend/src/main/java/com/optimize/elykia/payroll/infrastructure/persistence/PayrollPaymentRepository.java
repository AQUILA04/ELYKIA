package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PayrollPaymentRepository extends JpaRepository<PayrollPayment, Long> {

    List<PayrollPayment> findByPayrollRunIdOrderByPaidAtDesc(Long payrollRunId);

    List<PayrollPayment> findByPayslipIdOrderByPaidAtDesc(Long payslipId);
}
