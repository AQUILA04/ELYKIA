package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.StockCount;
import com.optimize.elykia.inventory.domain.StockCountStatus;
import com.optimize.elykia.inventory.domain.StockCountType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface StockCountRepository extends JpaRepository<StockCount, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM StockCount c WHERE c.id = :id")
    Optional<StockCount> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT c FROM StockCount c
            WHERE (:agencyId IS NULL OR c.agencyId = :agencyId)
              AND (:status IS NULL OR c.status = :status)
              AND (:type IS NULL OR c.countType = :type)
              AND (:fromDate IS NULL OR c.plannedDate >= :fromDate)
              AND (:toDate IS NULL OR c.plannedDate <= :toDate)
            """)
    Page<StockCount> search(
            @Param("agencyId") Long agencyId,
            @Param("status") StockCountStatus status,
            @Param("type") StockCountType type,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);

    long countByAgencyIdAndStatus(Long agencyId, StockCountStatus status);

    @org.springframework.data.jpa.repository.Query("""
            SELECT COUNT(c) FROM StockCount c
            WHERE c.status IN :statuses AND (:agencyId IS NULL OR c.agencyId = :agencyId)
            """)
    long countOpen(@org.springframework.data.repository.query.Param("agencyId") Long agencyId,
                   @org.springframework.data.repository.query.Param("statuses")
                   java.util.Collection<com.optimize.elykia.inventory.domain.StockCountStatus> statuses);
}
