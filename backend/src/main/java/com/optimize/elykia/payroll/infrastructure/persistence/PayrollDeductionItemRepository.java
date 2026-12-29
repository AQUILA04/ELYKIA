package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollDeductionItem;
import com.optimize.elykia.payroll.domain.PayrollDeductionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PayrollDeductionItemRepository extends JpaRepository<PayrollDeductionItem, Long> {

    List<PayrollDeductionItem> findByStaffMemberIdAndPayrollMonthAndStatusOrderByPriorityOrderAscIdAsc(
            Long staffMemberId, String payrollMonth, PayrollDeductionStatus status);

    List<PayrollDeductionItem> findByPayrollMonthOrderByPriorityOrderAscIdAsc(String payrollMonth);

    List<PayrollDeductionItem> findByAgencyIdAndPayrollMonthOrderByPriorityOrderAscIdAsc(Long agencyId, String payrollMonth);

    /** Retenues en attente jusqu'au mois donné inclus (reports des mois précédents compris). */
    List<PayrollDeductionItem> findByStaffMemberIdAndPayrollMonthLessThanEqualAndStatusOrderByPayrollMonthAscPriorityOrderAscIdAsc(
            Long staffMemberId, String payrollMonth, PayrollDeductionStatus status);

    boolean existsByDebtDocumentIdAndStatus(Long debtDocumentId, PayrollDeductionStatus status);
}
