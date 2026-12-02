package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceMonthClosure;
import com.optimize.elykia.finance.domain.FinanceMonthStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface FinanceMonthClosureRepository extends JpaRepository<FinanceMonthClosure, Long> {

    Optional<FinanceMonthClosure> findByAgencyIdAndMonthStart(Long agencyId, LocalDate monthStart);

    boolean existsByAgencyIdAndMonthStartAndStatus(Long agencyId, LocalDate monthStart, FinanceMonthStatus status);
}
