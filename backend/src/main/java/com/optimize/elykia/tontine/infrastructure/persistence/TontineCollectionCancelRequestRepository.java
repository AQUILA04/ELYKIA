package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineCollectionCancelRequest;
import com.optimize.elykia.tontine.domain.TontineRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TontineCollectionCancelRequestRepository extends JpaRepository<TontineCollectionCancelRequest, Long> {

    boolean existsByTontineCollectionIdAndStatus(Long tontineCollectionId, TontineRequestStatus status);

    long countByStatus(TontineRequestStatus status);

    long countByAgencyIdAndStatus(Long agencyId, TontineRequestStatus status);

    @Query("""
            SELECT COUNT(r) FROM TontineCollectionCancelRequest r
            JOIN TontineMember m ON m.id = r.tontineMemberId
            WHERE m.tontineSession.id = :sessionId
              AND r.status = :status
            """)
    long countBySessionIdAndStatus(@Param("sessionId") Long sessionId, @Param("status") TontineRequestStatus status);

    @Query("""
            SELECT r FROM TontineCollectionCancelRequest r
            WHERE (:agencyId IS NULL OR r.agencyId = :agencyId)
              AND (:status IS NULL OR r.status = :status)
              AND (:commercial IS NULL OR LOWER(r.commercialUsername) = LOWER(CAST(:commercial AS String)))
            ORDER BY r.requestedAt DESC
            """)
    Page<TontineCollectionCancelRequest> search(
            @Param("agencyId") Long agencyId,
            @Param("status") TontineRequestStatus status,
            @Param("commercial") String commercial,
            Pageable pageable);

    List<TontineCollectionCancelRequest> findByTontineCollectionIdOrderByRequestedAtDesc(Long tontineCollectionId);
}
