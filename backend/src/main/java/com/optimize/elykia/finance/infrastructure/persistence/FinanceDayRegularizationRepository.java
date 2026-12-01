package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceDayRegularization;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FinanceDayRegularizationRepository extends JpaRepository<FinanceDayRegularization, Long> {
}
