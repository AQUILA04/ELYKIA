package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.SaleDayRegularization;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleDayRegularizationRepository extends JpaRepository<SaleDayRegularization, Long> {
}
