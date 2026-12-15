package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollDisputeStatus;
import com.optimize.elykia.payroll.domain.PayrollEarningDispute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PayrollEarningDisputeRepository extends JpaRepository<PayrollEarningDispute, Long> {

    List<PayrollEarningDispute> findByStaffMemberIdOrderByCreatedAtDesc(Long staffMemberId);

    List<PayrollEarningDispute> findByStatusOrderByCreatedAtDesc(PayrollDisputeStatus status);

    boolean existsByDailyEarningIdAndStatus(Long dailyEarningId, PayrollDisputeStatus status);
}
