package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.PurchaseOrder;
import com.optimize.elykia.inventory.domain.PurchaseOrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PurchaseOrder p LEFT JOIN FETCH p.lines WHERE p.id = :id")
    Optional<PurchaseOrder> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT p FROM PurchaseOrder p LEFT JOIN FETCH p.lines LEFT JOIN FETCH p.supplier WHERE p.id = :id")
    Optional<PurchaseOrder> findByIdWithLines(@Param("id") Long id);

    @Query(value = """
            SELECT p FROM PurchaseOrder p
            JOIN FETCH p.supplier s
            WHERE (:agencyId IS NULL OR p.agencyId = :agencyId)
              AND (:status IS NULL OR p.status = :status)
              AND (:supplierId IS NULL OR s.id = :supplierId)
              AND (:fromDate IS NULL OR p.orderDate >= :fromDate)
              AND (:toDate IS NULL OR p.orderDate <= :toDate)
              AND (:q IS NULL OR :q = '' OR LOWER(p.reference) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(s.name) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """,
            countQuery = """
            SELECT COUNT(p) FROM PurchaseOrder p
            JOIN p.supplier s
            WHERE (:agencyId IS NULL OR p.agencyId = :agencyId)
              AND (:status IS NULL OR p.status = :status)
              AND (:supplierId IS NULL OR s.id = :supplierId)
              AND (:fromDate IS NULL OR p.orderDate >= :fromDate)
              AND (:toDate IS NULL OR p.orderDate <= :toDate)
              AND (:q IS NULL OR :q = '' OR LOWER(p.reference) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(s.name) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """)
    Page<PurchaseOrder> search(
            @Param("agencyId") Long agencyId,
            @Param("status") PurchaseOrderStatus status,
            @Param("supplierId") Long supplierId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("q") String q,
            Pageable pageable);

    @Query("""
            SELECT COALESCE(SUM(l.quantityOrdered - l.quantityReceived), 0)
            FROM PurchaseOrderLine l
            JOIN l.purchaseOrder p
            WHERE p.agencyId = :agencyId
              AND l.articleId = :articleId
              AND p.status IN :openStatuses
              AND l.quantityOrdered > l.quantityReceived
            """)
    Integer sumPendingOrderedByAgencyAndArticle(
            @Param("agencyId") Long agencyId,
            @Param("articleId") Long articleId,
            @Param("openStatuses") List<PurchaseOrderStatus> openStatuses);

    @Query("""
            SELECT COALESCE(SUM((l.quantityOrdered - l.quantityReceived) * l.unitPrice), 0)
            FROM PurchaseOrderLine l
            JOIN l.purchaseOrder p
            WHERE (:agencyId IS NULL OR p.agencyId = :agencyId)
              AND p.status IN :openStatuses
              AND l.quantityOrdered > l.quantityReceived
            """)
    Double sumPendingOrderedValue(
            @Param("agencyId") Long agencyId,
            @Param("openStatuses") List<PurchaseOrderStatus> openStatuses);

    /** Tableau de bord : bons de commande attendus (envoyés ou partiellement reçus), les plus anciens d'abord. */
    @Query("""
            SELECT p FROM PurchaseOrder p
            WHERE p.status IN :statuses AND (:agencyId IS NULL OR p.agencyId = :agencyId)
            ORDER BY p.orderDate ASC, p.id ASC
            """)
    List<PurchaseOrder> findAwaiting(@Param("agencyId") Long agencyId,
                                     @Param("statuses") java.util.Collection<PurchaseOrderStatus> statuses,
                                     Pageable pageable);

    @Query("""
            SELECT COUNT(p) FROM PurchaseOrder p
            WHERE p.status IN :statuses AND (:agencyId IS NULL OR p.agencyId = :agencyId)
            """)
    long countByStatuses(@Param("agencyId") Long agencyId,
                         @Param("statuses") java.util.Collection<PurchaseOrderStatus> statuses);
}
