package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineSyncItemType;
import com.optimize.elykia.tontine.domain.TontineSyncRejection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface TontineSyncRejectionRepository extends JpaRepository<TontineSyncRejection, Long> {

    List<TontineSyncRejection> findByMobileReferenceAndItemTypeAndResolvedAtIsNull(
            String mobileReference, TontineSyncItemType itemType);

    long countByAgencyIdAndResolvedAtIsNull(Long agencyId);

    long countByResolvedAtIsNull();

    long countByTontineSessionIdAndResolvedAtIsNull(Long tontineSessionId);

    long countByAgencyIdAndItemTypeAndRejectedAtBetweenAndResolvedAtIsNull(
            Long agencyId, TontineSyncItemType itemType, LocalDateTime start, LocalDateTime end);

    long countByAgencyIdAndRejectedAtGreaterThanEqual(Long agencyId, LocalDateTime since);

    @Query("""
            SELECT r FROM TontineSyncRejection r
            WHERE (:agencyId IS NULL OR r.agencyId = :agencyId)
              AND (:commercial IS NULL OR LOWER(r.commercialUsername) = LOWER(CAST(:commercial AS String)))
              AND (:itemType IS NULL OR r.itemType = :itemType)
              AND (:unresolvedOnly = false OR r.resolvedAt IS NULL)
              AND (CAST(:from AS timestamp) IS NULL OR r.rejectedAt >= :from)
              AND (CAST(:to AS timestamp) IS NULL OR r.rejectedAt <= :to)
            ORDER BY r.rejectedAt DESC
            """)
    Page<TontineSyncRejection> search(
            @Param("agencyId") Long agencyId,
            @Param("commercial") String commercial,
            @Param("itemType") TontineSyncItemType itemType,
            @Param("unresolvedOnly") boolean unresolvedOnly,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Pageable pageable);
}
