package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CashCount;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashCountRepository extends JpaRepository<CashCount, Long> {
}
