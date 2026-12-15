package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollEarningAdjustment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface PayrollEarningAdjustmentRepository extends JpaRepository<PayrollEarningAdjustment, Long> {

    List<PayrollEarningAdjustment> findByStaffMemberIdAndTargetDateBetweenOrderByCreatedAtDesc(
            Long staffMemberId, LocalDate from, LocalDate to);

    List<PayrollEarningAdjustment> findByStaffMemberIdAndAppliedInRunIdIsNullAndTargetDateBetween(
            Long staffMemberId, LocalDate from, LocalDate to);
}
