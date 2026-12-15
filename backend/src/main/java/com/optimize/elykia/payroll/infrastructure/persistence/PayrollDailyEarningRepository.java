package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PayrollDailyEarningRepository extends JpaRepository<PayrollDailyEarning, Long> {

    Optional<PayrollDailyEarning> findByStaffMemberIdAndBusinessDate(Long staffMemberId, LocalDate businessDate);

    List<PayrollDailyEarning> findByStaffMemberIdAndBusinessDateBetweenOrderByBusinessDateAsc(
            Long staffMemberId, LocalDate from, LocalDate to);

    List<PayrollDailyEarning> findByAgencyIdAndBusinessDateBetweenOrderByBusinessDateDesc(
            Long agencyId, LocalDate from, LocalDate to);

    List<PayrollDailyEarning> findByBusinessDateBetweenOrderByBusinessDateDesc(LocalDate from, LocalDate to);
}
