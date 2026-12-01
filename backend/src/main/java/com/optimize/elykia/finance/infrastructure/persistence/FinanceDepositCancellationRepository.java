package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceDepositCancellation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FinanceDepositCancellationRepository extends JpaRepository<FinanceDepositCancellation, Long> {

    Optional<FinanceDepositCancellation> findByDepositId(Long depositId);
}
