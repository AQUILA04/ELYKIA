package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceDay;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FinanceDayRepository extends JpaRepository<FinanceDay, Long> {

    Optional<FinanceDay> findByAgencyIdAndBusinessDate(Long agencyId, LocalDate businessDate);

    List<FinanceDay> findByAgencyIdAndBusinessDateBetween(Long agencyId, LocalDate start, LocalDate end);

    List<FinanceDay> findByBusinessDateBetween(LocalDate start, LocalDate end);
}
