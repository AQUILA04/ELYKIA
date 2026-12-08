package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineMemberSettlement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TontineMemberSettlementRepository extends JpaRepository<TontineMemberSettlement, Long> {
    Optional<TontineMemberSettlement> findByTontineMemberId(Long tontineMemberId);

    boolean existsByTontineMemberId(Long tontineMemberId);

    Page<TontineMemberSettlement> findByTontineSessionIdOrderByDecidedAtDesc(Long tontineSessionId, Pageable pageable);

    long countByTontineSessionId(Long tontineSessionId);
}
