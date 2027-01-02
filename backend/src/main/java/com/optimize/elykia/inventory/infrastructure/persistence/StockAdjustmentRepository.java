package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.StockAdjustment;
import com.optimize.elykia.inventory.domain.StockAdjustmentOrigin;
import com.optimize.elykia.inventory.domain.StockAdjustmentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface StockAdjustmentRepository extends JpaRepository<StockAdjustment, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM StockAdjustment a LEFT JOIN FETCH a.lines WHERE a.id = :id")
    Optional<StockAdjustment> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT a FROM StockAdjustment a LEFT JOIN FETCH a.lines WHERE a.id = :id")
    Optional<StockAdjustment> findByIdWithLines(@Param("id") Long id);

    @Query("""
            SELECT a FROM StockAdjustment a
            WHERE (:agencyId IS NULL OR a.agencyId = :agencyId)
              AND (:status IS NULL OR a.status = :status)
              AND (:reasonCode IS NULL OR :reasonCode = '' OR a.reasonCode = CAST(:reasonCode AS String))
              AND (:origin IS NULL OR a.originType = :origin)
              AND (CAST(:fromDt AS LocalDateTime) IS NULL OR a.createdAt >= :fromDt)
              AND (CAST(:toDt AS LocalDateTime) IS NULL OR a.createdAt <= :toDt)
            """)
    Page<StockAdjustment> search(
            @Param("agencyId") Long agencyId,
            @Param("status") StockAdjustmentStatus status,
            @Param("reasonCode") String reasonCode,
            @Param("origin") StockAdjustmentOrigin origin,
            @Param("fromDt") LocalDateTime fromDt,
            @Param("toDt") LocalDateTime toDt,
            Pageable pageable);

    long countByAgencyIdAndStatus(Long agencyId, StockAdjustmentStatus status);

    @Query("""
            SELECT COUNT(a), COALESCE(SUM(a.totalValue), 0) FROM StockAdjustment a
            WHERE a.status = com.optimize.elykia.inventory.domain.StockAdjustmentStatus.SUBMITTED
              AND (:agencyId IS NULL OR a.agencyId = :agencyId)
            """)
    java.util.List<Object[]> submittedTotals(@Param("agencyId") Long agencyId);
}
