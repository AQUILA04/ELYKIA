package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineMembershipRequest;
import com.optimize.elykia.tontine.domain.TontineRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TontineMembershipRequestRepository extends JpaRepository<TontineMembershipRequest, Long> {

    boolean existsByClientIdAndTontineSessionIdAndStatus(
            Long clientId, Long tontineSessionId, TontineRequestStatus status);

    java.util.Optional<TontineMembershipRequest> findFirstByClientIdAndTontineSessionIdAndStatusOrderByRequestedAtDesc(
            Long clientId, Long tontineSessionId, TontineRequestStatus status);

    List<TontineMembershipRequest> findByClientIdOrderByRequestedAtDesc(Long clientId);

    List<TontineMembershipRequest> findByStatus(TontineRequestStatus status);

    long countByAgencyIdAndStatus(Long agencyId, TontineRequestStatus status);

    long countByStatus(TontineRequestStatus status);

    @Query("""
            SELECT r FROM TontineMembershipRequest r
            WHERE (:agencyId IS NULL OR r.agencyId = :agencyId)
              AND (:status IS NULL OR r.status = :status)
              AND (:sessionId IS NULL OR r.tontineSessionId = :sessionId)
            ORDER BY r.requestedAt DESC
            """)
    Page<TontineMembershipRequest> search(
            @Param("agencyId") Long agencyId,
            @Param("status") TontineRequestStatus status,
            @Param("sessionId") Long sessionId,
            Pageable pageable);
}
