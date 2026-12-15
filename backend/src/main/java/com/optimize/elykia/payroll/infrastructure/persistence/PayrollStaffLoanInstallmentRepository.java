package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollInstallmentStatus;
import com.optimize.elykia.payroll.domain.PayrollStaffLoanInstallment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PayrollStaffLoanInstallmentRepository extends JpaRepository<PayrollStaffLoanInstallment, Long> {

    @Query("""
            SELECT i FROM PayrollStaffLoanInstallment i
            JOIN i.loan l
            WHERE l.staffMemberId = :staffMemberId
              AND l.status = com.optimize.elykia.payroll.domain.PayrollLoanStatus.ACTIVE
              AND i.dueMonth <= :dueMonth
              AND i.status = :status
            ORDER BY i.dueMonth ASC, i.installmentNumber ASC
            """)
    List<PayrollStaffLoanInstallment> findDueForMemberAndMonth(
            @Param("staffMemberId") Long staffMemberId,
            @Param("dueMonth") String dueMonth,
            @Param("status") PayrollInstallmentStatus status);
}
