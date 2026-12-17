package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FiscalYearAgencyClosure;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FiscalYearAgencyClosureRepository extends JpaRepository<FiscalYearAgencyClosure, Long> {
    Optional<FiscalYearAgencyClosure> findByYearAndAgencyId(int year, Long agencyId);

    List<FiscalYearAgencyClosure> findByYear(int year);

    boolean existsByYearAndAgencyIdAndClosedAtIsNotNull(int year, Long agencyId);
}
