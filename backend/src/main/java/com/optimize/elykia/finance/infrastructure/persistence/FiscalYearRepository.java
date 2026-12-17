package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FiscalYear;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FiscalYearRepository extends JpaRepository<FiscalYear, Long> {
    Optional<FiscalYear> findByYear(int year);

    boolean existsByYearAndClosedAtIsNotNull(int year);
}
