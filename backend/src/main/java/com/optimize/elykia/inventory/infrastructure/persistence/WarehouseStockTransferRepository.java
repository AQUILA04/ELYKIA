package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.WarehouseStockTransfer;
import com.optimize.elykia.inventory.domain.WarehouseTransferStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WarehouseStockTransferRepository extends JpaRepository<WarehouseStockTransfer, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM WarehouseStockTransfer t LEFT JOIN FETCH t.items WHERE t.id = :id")
    Optional<WarehouseStockTransfer> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT t FROM WarehouseStockTransfer t LEFT JOIN FETCH t.items WHERE t.id = :id")
    Optional<WarehouseStockTransfer> findByIdWithItems(@Param("id") Long id);

    @Query("""
            SELECT t FROM WarehouseStockTransfer t
            WHERE (:agencyId IS NULL OR t.sourceAgencyId = :agencyId OR t.targetAgencyId = :agencyId)
              AND (:status IS NULL OR t.status = :status)
            ORDER BY t.createdAt DESC, t.id DESC
            """)
    Page<WarehouseStockTransfer> search(
            @Param("agencyId") Long agencyId,
            @Param("status") WarehouseTransferStatus status,
            Pageable pageable);

    /** Recherche par sens : {@code IN} (agence destinataire), {@code OUT} (agence d'origine), sinon les deux. */
    @Query("""
            SELECT t FROM WarehouseStockTransfer t
            WHERE (:agencyId IS NULL
                   OR (:direction = 'IN' AND t.targetAgencyId = :agencyId)
                   OR (:direction = 'OUT' AND t.sourceAgencyId = :agencyId)
                   OR (:direction = 'ALL' AND (t.sourceAgencyId = :agencyId OR t.targetAgencyId = :agencyId)))
              AND (:status IS NULL OR t.status = :status)
            ORDER BY t.createdAt DESC, t.id DESC
            """)
    Page<WarehouseStockTransfer> searchByDirection(
            @Param("agencyId") Long agencyId,
            @Param("direction") String direction,
            @Param("status") WarehouseTransferStatus status,
            Pageable pageable);

    /** Transferts expédiés non encore reçus (en transit), pour une agence d'origine ou de destination. */
    @Query("""
            SELECT COUNT(t), COALESCE(SUM(i.quantityShipped), 0),
                   COALESCE(SUM(i.quantityShipped * COALESCE(i.averageUnitCost, 0)), 0)
            FROM WarehouseStockTransfer t JOIN t.items i
            WHERE t.status = com.optimize.elykia.inventory.domain.WarehouseTransferStatus.SHIPPED
              AND (:agencyId IS NULL OR t.sourceAgencyId = :agencyId OR t.targetAgencyId = :agencyId)
            """)
    List<Object[]> inTransitTotals(@Param("agencyId") Long agencyId);

    /** Écarts constatés à la réception depuis une date. */
    @Query("""
            SELECT COUNT(DISTINCT t.id), COALESCE(SUM(i.discrepancyQuantity), 0),
                   COALESCE(SUM(i.discrepancyQuantity * COALESCE(i.averageUnitCost, 0)), 0)
            FROM WarehouseStockTransfer t JOIN t.items i
            WHERE t.status = com.optimize.elykia.inventory.domain.WarehouseTransferStatus.RECEIVED_WITH_DISCREPANCY
              AND i.discrepancyQuantity > 0
              AND t.receivedAt >= :since
              AND (:agencyId IS NULL OR t.sourceAgencyId = :agencyId OR t.targetAgencyId = :agencyId)
            """)
    List<Object[]> discrepancyTotals(@Param("agencyId") Long agencyId, @Param("since") java.time.LocalDateTime since);

    @Query("SELECT COALESCE(MAX(t.id), 0) FROM WarehouseStockTransfer t")
    Long findMaxId();

    /** Tableau de bord Stock : transferts inter-agences non clos et reçus sur la période. */
    long countByStatusIn(java.util.Collection<com.optimize.elykia.inventory.domain.WarehouseTransferStatus> statuses);

    long countByStatusAndReceivedAtGreaterThanEqual(
            com.optimize.elykia.inventory.domain.WarehouseTransferStatus status,
            java.time.LocalDateTime since);
}
