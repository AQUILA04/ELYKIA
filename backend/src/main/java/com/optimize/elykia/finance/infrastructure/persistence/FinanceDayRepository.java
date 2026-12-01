package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceDay;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface FinanceDayRepository extends JpaRepository<FinanceDay, Long> {

    Optional<FinanceDay> findByAgencyIdAndBusinessDate(Long agencyId, LocalDate businessDate);
}
