package com.optimize.elykia.commercialstock.infrastructure.persistence;

import com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.domain.CommercialStockReturn;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface CommercialStockReturnRepository extends JpaRepository<CommercialStockReturn, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM CommercialStockReturn r LEFT JOIN FETCH r.items WHERE r.id = :id")
    Optional<CommercialStockReturn> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT r FROM CommercialStockReturn r LEFT JOIN FETCH r.items WHERE r.id = :id")
    Optional<CommercialStockReturn> findByIdWithItems(@Param("id") Long id);

    /**
     * Quantité réservée par les demandes de retour du commercial pas encore validées (créées ou contrôlées) :
     * elle n'est plus vendable tant que la demande n'est pas annulée ou refusée.
     */
    @Query("""
            SELECT COALESCE(SUM(i.quantity), 0) FROM CommercialStockReturnItem i JOIN i.stockReturn r
            WHERE lower(r.commercialUsername) = lower(:collector)
              AND i.articleId = :articleId
              AND r.activityType = :activityType
              AND r.status IN (com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus.CREATED,
                               com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus.INSPECTED)
            """)
    Long sumPendingReturnQuantity(@Param("collector") String collector,
                                  @Param("articleId") Long articleId,
                                  @Param("activityType") StockActivityType activityType);

    Optional<CommercialStockReturn> findByLegacyCreditReturnId(Long legacyCreditReturnId);

    Optional<CommercialStockReturn> findByLegacyTontineReturnId(Long legacyTontineReturnId);

    @Query("SELECT COALESCE(MAX(r.id), 0) FROM CommercialStockReturn r")
    Long findMaxId();

    @Query("""
            SELECT r FROM CommercialStockReturn r
            WHERE (:agencyId IS NULL OR r.agencyId = :agencyId)
              AND (:commercialUsername IS NULL OR r.commercialUsername = :commercialUsername)
              AND (:activityType IS NULL OR r.activityType = :activityType)
              AND (:status IS NULL OR r.status = :status)
              AND (CAST(:startDate AS date) IS NULL OR r.returnDate >= :startDate)
              AND (CAST(:endDate AS date) IS NULL OR r.returnDate <= :endDate)
            ORDER BY r.returnDate DESC, r.id DESC
            """)
    Page<CommercialStockReturn> search(
            @Param("agencyId") Long agencyId,
            @Param("commercialUsername") String commercialUsername,
            @Param("activityType") StockActivityType activityType,
            @Param("status") CommercialStockReturnStatus status,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable);

    /** Compteurs du menu : retours de stock à traiter, toutes agences ou une agence. */
    long countByStatusIn(java.util.Collection<com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus> statuses);

    long countByStatusInAndAgencyId(
            java.util.Collection<com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus> statuses,
            Long agencyId);

    /** Écran Retours (maquette 08) : retours par statuts, recherche sur la référence ou le commercial. */
    @Query("""
            SELECT r FROM CommercialStockReturn r
            WHERE r.status IN :statuses
              AND (:agencyId IS NULL OR r.agencyId = :agencyId)
              AND (:q IS NULL OR :q = '' OR LOWER(r.reference) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(r.commercialUsername) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """)
    Page<CommercialStockReturn> searchByStatuses(
            @Param("statuses") java.util.Collection<CommercialStockReturnStatus> statuses,
            @Param("agencyId") Long agencyId,
            @Param("q") String q,
            Pageable pageable);

    @Query("SELECT DISTINCT r FROM CommercialStockReturn r LEFT JOIN FETCH r.items WHERE r.id IN :ids")
    java.util.List<CommercialStockReturn> findWithItemsByIdIn(@Param("ids") java.util.Collection<Long> ids);

    @Query("""
            SELECT r.status, COUNT(r) FROM CommercialStockReturn r
            WHERE (:agencyId IS NULL OR r.agencyId = :agencyId)
            GROUP BY r.status
            """)
    java.util.List<Object[]> countGroupedByStatus(@Param("agencyId") Long agencyId);

    /**
     * Statistiques de retour d'un commercial : nombre de retours, déclaré, bon, abîmé, périmé, manquant.
     * Un retour validé sans contrôle compte toute sa quantité comme bonne.
     */
    @Query("""
            SELECT COUNT(DISTINCT r.id), COALESCE(SUM(i.quantity), 0),
                   COALESCE(SUM(COALESCE(i.quantityGood, i.quantity)), 0),
                   COALESCE(SUM(COALESCE(i.quantityDamaged, 0)), 0),
                   COALESCE(SUM(COALESCE(i.quantityExpired, 0)), 0),
                   COALESCE(SUM(COALESCE(i.quantityMissing, 0)), 0)
            FROM CommercialStockReturnItem i JOIN i.stockReturn r
            WHERE r.commercialUsername = :username
              AND r.status IN :statuses
              AND r.receivedDate >= :since
            """)
    java.util.List<Object[]> returnStats(
            @Param("username") String username,
            @Param("statuses") java.util.Collection<CommercialStockReturnStatus> statuses,
            @Param("since") LocalDate since);
}
