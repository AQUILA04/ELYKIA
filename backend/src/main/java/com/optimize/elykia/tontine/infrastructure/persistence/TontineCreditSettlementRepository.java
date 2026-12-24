package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineCreditSettlement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TontineCreditSettlementRepository extends JpaRepository<TontineCreditSettlement, Long> {

    List<TontineCreditSettlement> findByTontineDeliveryIdAndReversedFalseOrderByIdAsc(Long tontineDeliveryId);

    List<TontineCreditSettlement> findByTontineMember_IdAndReversedFalseOrderByIdAsc(Long tontineMemberId);

    boolean existsByIdempotencyKey(String idempotencyKey);

    Optional<TontineCreditSettlement> findByIdempotencyKey(String idempotencyKey);
}
