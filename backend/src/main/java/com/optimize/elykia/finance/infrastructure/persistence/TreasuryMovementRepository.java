package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.TreasuryMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;

public interface TreasuryMovementRepository extends JpaRepository<TreasuryMovement, Long> {

    boolean existsBySourceTypeAndSourceId(String sourceType, String sourceId);

    Page<TreasuryMovement> findByAgencyId(Long agencyId, Pageable pageable);

    @Query("select coalesce(sum(m.amount), 0) from TreasuryMovement m where m.toAccountId = :accountId")
    BigDecimal sumIncoming(@Param("accountId") Long accountId);

    @Query("select coalesce(sum(m.amount), 0) from TreasuryMovement m where m.fromAccountId = :accountId")
    BigDecimal sumOutgoing(@Param("accountId") Long accountId);
}
