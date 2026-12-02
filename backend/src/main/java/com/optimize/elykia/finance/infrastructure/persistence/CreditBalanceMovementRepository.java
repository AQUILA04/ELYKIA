package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CreditBalanceMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CreditBalanceMovementRepository extends JpaRepository<CreditBalanceMovement, Long> {

    boolean existsBySourceTypeAndSourceId(String sourceType, String sourceId);

    List<CreditBalanceMovement> findBySourceTypeAndSourceId(String sourceType, String sourceId);
}
