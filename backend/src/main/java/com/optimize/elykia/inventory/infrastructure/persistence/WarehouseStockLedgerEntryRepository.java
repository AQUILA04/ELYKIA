package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.WarehouseStockLedgerEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface WarehouseStockLedgerEntryRepository extends JpaRepository<WarehouseStockLedgerEntry, Long> {

    List<WarehouseStockLedgerEntry> findByAgencyIdAndArticleIdOrderByOccurredAtDescIdDesc(
            Long agencyId,
            Long articleId);

    @Query("""
            SELECT e FROM WarehouseStockLedgerEntry e
            WHERE (:agencyId IS NULL OR e.agencyId = :agencyId)
              AND (:articleId IS NULL OR e.articleId = :articleId)
              AND (:movementType IS NULL OR e.movementType = :movementType)
              AND (CAST(:startDate AS date) IS NULL OR e.operationDate >= :startDate)
              AND (CAST(:endDate AS date) IS NULL OR e.operationDate <= :endDate)
            ORDER BY e.occurredAt DESC, e.id DESC
            """)
    Page<WarehouseStockLedgerEntry> search(
            @Param("agencyId") Long agencyId,
            @Param("articleId") Long articleId,
            @Param("movementType") String movementType,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable);

    @Query("""
            SELECT e FROM WarehouseStockLedgerEntry e
            WHERE (:agencyId IS NULL OR e.agencyId = :agencyId)
              AND (:articleId IS NULL OR e.articleId = :articleId)
              AND (:movementType IS NULL OR :movementType = '' OR e.movementType = CAST(:movementType AS String))
              AND (:documentType IS NULL OR :documentType = '' OR e.documentType = CAST(:documentType AS String) OR e.referenceType = CAST(:documentType AS String))
              AND (CAST(:startDate AS date) IS NULL OR e.operationDate >= :startDate)
              AND (CAST(:endDate AS date) IS NULL OR e.operationDate <= :endDate)
              AND (:q IS NULL OR :q = '' OR LOWER(COALESCE(e.referenceCode, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(e.reason, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(e.beneficiary, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(e.performedBy, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """)
    Page<WarehouseStockLedgerEntry> searchV2(
            @Param("agencyId") Long agencyId,
            @Param("articleId") Long articleId,
            @Param("q") String q,
            @Param("movementType") String movementType,
            @Param("documentType") String documentType,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable);

    @Query("""
            SELECT COALESCE(SUM(CASE WHEN e.quantityDelta > 0 THEN e.quantityDelta ELSE 0 END), 0),
                   COALESCE(SUM(CASE WHEN e.quantityDelta < 0 THEN -e.quantityDelta ELSE 0 END), 0),
                   COUNT(e),
                   COALESCE(SUM(CASE WHEN e.quantityDelta > 0 THEN COALESCE(e.totalCost, 0) ELSE 0 END), 0),
                   COALESCE(SUM(CASE WHEN e.quantityDelta < 0 THEN COALESCE(e.totalCost, 0) ELSE 0 END), 0)
            FROM WarehouseStockLedgerEntry e
            WHERE (:agencyId IS NULL OR e.agencyId = :agencyId)
              AND (:articleId IS NULL OR e.articleId = :articleId)
              AND (:movementType IS NULL OR :movementType = '' OR e.movementType = CAST(:movementType AS String))
              AND (:documentType IS NULL OR :documentType = '' OR e.documentType = CAST(:documentType AS String) OR e.referenceType = CAST(:documentType AS String))
              AND (CAST(:startDate AS date) IS NULL OR e.operationDate >= :startDate)
              AND (CAST(:endDate AS date) IS NULL OR e.operationDate <= :endDate)
              AND (:q IS NULL OR :q = '' OR LOWER(COALESCE(e.referenceCode, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(e.reason, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(e.beneficiary, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(e.performedBy, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """)
    List<Object[]> summarizeV2(
            @Param("agencyId") Long agencyId,
            @Param("articleId") Long articleId,
            @Param("q") String q,
            @Param("movementType") String movementType,
            @Param("documentType") String documentType,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    /**
     * Sorties « consommation » par position depuis une date (ventes, livraisons, transferts sortants) :
     * les corrections (ajustements, inventaires, remises à zéro) sont exclues de la moyenne.
     * Lignes : agencyId, articleId, quantité sortie.
     */
    @Query("""
            SELECT e.agencyId, e.articleId, SUM(-e.quantityDelta)
            FROM WarehouseStockLedgerEntry e
            WHERE e.quantityDelta < 0
              AND e.occurredAt >= :since
              AND e.movementType NOT IN ('ADJUSTMENT', 'INVENTORY_ADJUSTMENT', 'RESET')
            GROUP BY e.agencyId, e.articleId
            """)
    List<Object[]> sumConsumptionSince(@Param("since") java.time.LocalDateTime since);

    /** Dernière sortie par position (toutes dates). Lignes : agencyId, articleId, date. */
    @Query("""
            SELECT e.agencyId, e.articleId, MAX(e.occurredAt)
            FROM WarehouseStockLedgerEntry e
            WHERE e.quantityDelta < 0
              AND e.movementType NOT IN ('ADJUSTMENT', 'INVENTORY_ADJUSTMENT', 'RESET')
            GROUP BY e.agencyId, e.articleId
            """)
    List<Object[]> findLastConsumptionByPosition();

    /** Tableau de bord : entrées et sorties valorisées par mois depuis une date (agence ou toutes). */
    @Query("""
            SELECT EXTRACT(YEAR FROM e.operationDate), EXTRACT(MONTH FROM e.operationDate),
                   COALESCE(SUM(CASE WHEN e.quantityDelta > 0 THEN e.totalCost ELSE 0.0 END), 0),
                   COALESCE(SUM(CASE WHEN e.quantityDelta < 0 THEN e.totalCost ELSE 0.0 END), 0)
            FROM WarehouseStockLedgerEntry e
            WHERE e.operationDate >= :since
              AND (:agencyId IS NULL OR e.agencyId = :agencyId)
            GROUP BY EXTRACT(YEAR FROM e.operationDate), EXTRACT(MONTH FROM e.operationDate)
            """)
    List<Object[]> monthlyFlows(@Param("agencyId") Long agencyId, @Param("since") LocalDate since);
}
