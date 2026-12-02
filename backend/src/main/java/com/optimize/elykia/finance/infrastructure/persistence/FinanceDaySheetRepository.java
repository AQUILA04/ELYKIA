package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceDaySheet;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface FinanceDaySheetRepository extends JpaRepository<FinanceDaySheet, Long> {

    Optional<FinanceDaySheet> findByAgencyIdAndCommercialUsernameAndBusinessDate(
            Long agencyId, String commercialUsername, LocalDate businessDate);
}
