package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FiscalYearCheck;
import com.optimize.elykia.finance.domain.FiscalYearCheckCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FiscalYearCheckRepository extends JpaRepository<FiscalYearCheck, Long> {
    List<FiscalYearCheck> findByYearAndAgencyId(int year, Long agencyId);

    Optional<FiscalYearCheck> findByYearAndAgencyIdAndCode(int year, Long agencyId, FiscalYearCheckCode code);
}
