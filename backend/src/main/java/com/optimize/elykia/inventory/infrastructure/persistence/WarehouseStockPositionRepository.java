package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.WarehouseStockPosition;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WarehouseStockPositionRepository extends JpaRepository<WarehouseStockPosition, Long> {

    Optional<WarehouseStockPosition> findByAgencyIdAndArticleId(Long agencyId, Long articleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM WarehouseStockPosition p WHERE p.agencyId = :agencyId AND p.articleId = :articleId")
    Optional<WarehouseStockPosition> findForUpdate(@Param("agencyId") Long agencyId, @Param("articleId") Long articleId);

    List<WarehouseStockPosition> findByAgencyId(Long agencyId);

    List<WarehouseStockPosition> findByAgencyIdAndArticleIdIn(Long agencyId, Collection<Long> articleIds);

    List<WarehouseStockPosition> findByArticleId(Long articleId);

    @Query("SELECT COALESCE(SUM(p.onHandQuantity), 0) FROM WarehouseStockPosition p WHERE p.articleId = :articleId")
    Integer sumOnHandByArticleId(@Param("articleId") Long articleId);

    @Query("SELECT COALESCE(SUM(p.reservedQuantity), 0) FROM WarehouseStockPosition p WHERE p.articleId = :articleId")
    Integer sumReservedByArticleId(@Param("articleId") Long articleId);

    @Query("SELECT DISTINCT p.articleId FROM WarehouseStockPosition p WHERE p.reservedQuantity > 0")
    List<Long> findArticleIdsWithReservedStock();

    @Query("SELECT COALESCE(SUM(CASE WHEN p.onHandQuantity > p.reservedQuantity THEN p.onHandQuantity - p.reservedQuantity ELSE 0 END), 0) "
            + "FROM WarehouseStockPosition p WHERE p.articleId = :articleId")
    Integer sumAvailableByArticleId(@Param("articleId") Long articleId);

    /** Tableau de bord Stock : positions magasin en rupture (stock physique nul ou négatif). */
    @Query("SELECT COUNT(p) FROM WarehouseStockPosition p WHERE p.onHandQuantity <= 0")
    long countOutOfStock();

    /** Positions encore en stock mais à ou sous leur seuil de réapprovisionnement. */
    @Query("SELECT COUNT(p) FROM WarehouseStockPosition p WHERE p.onHandQuantity > 0 AND p.reorderPoint IS NOT NULL AND p.reorderPoint > 0 AND p.onHandQuantity <= p.reorderPoint")
    long countAtOrBelowReorderPoint();

    @Query(value = """
            SELECT p FROM WarehouseStockPosition p
            JOIN com.optimize.elykia.inventory.domain.Articles a ON a.id = p.articleId
            WHERE (:agencyId IS NULL OR p.agencyId = :agencyId)
              AND (:state IS NULL OR p.stockState = :state)
              AND (:articleTypeId IS NULL OR EXISTS (SELECT 1 FROM ArticleType t WHERE t.id = :articleTypeId AND (t.name = a.type OR t.code = a.type)))
              AND (:bin IS NULL OR :bin = '' OR LOWER(COALESCE(p.binLocation, '')) LIKE LOWER(CONCAT('%', CAST(:bin AS String), '%')))
              AND (:q IS NULL OR :q = '' OR LOWER(CONCAT(COALESCE(a.type, ''), ' ', COALESCE(a.marque, ''), ' ', COALESCE(a.model, ''))) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(a.name, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(a.code, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """,
            countQuery = """
            SELECT COUNT(p) FROM WarehouseStockPosition p
            JOIN com.optimize.elykia.inventory.domain.Articles a ON a.id = p.articleId
            WHERE (:agencyId IS NULL OR p.agencyId = :agencyId)
              AND (:state IS NULL OR p.stockState = :state)
              AND (:articleTypeId IS NULL OR EXISTS (SELECT 1 FROM ArticleType t WHERE t.id = :articleTypeId AND (t.name = a.type OR t.code = a.type)))
              AND (:bin IS NULL OR :bin = '' OR LOWER(COALESCE(p.binLocation, '')) LIKE LOWER(CONCAT('%', CAST(:bin AS String), '%')))
              AND (:q IS NULL OR :q = '' OR LOWER(CONCAT(COALESCE(a.type, ''), ' ', COALESCE(a.marque, ''), ' ', COALESCE(a.model, ''))) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(a.name, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(a.code, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            """)
    org.springframework.data.domain.Page<WarehouseStockPosition> searchPositions(
            @Param("agencyId") Long agencyId,
            @Param("q") String q,
            @Param("state") com.optimize.elykia.inventory.domain.StockState state,
            @Param("articleTypeId") Long articleTypeId,
            @Param("bin") String bin,
            org.springframework.data.domain.Pageable pageable);

    @Query("""
            SELECT p.stockState, COUNT(p), COALESCE(SUM(p.onHandQuantity), 0), COALESCE(SUM(p.reservedQuantity), 0),
                   COALESCE(SUM(p.inTransitQuantity), 0), COALESCE(SUM(p.quarantineQuantity), 0)
            FROM WarehouseStockPosition p
            JOIN com.optimize.elykia.inventory.domain.Articles a ON a.id = p.articleId
            WHERE (:agencyId IS NULL OR p.agencyId = :agencyId)
              AND (:articleTypeId IS NULL OR EXISTS (SELECT 1 FROM ArticleType t WHERE t.id = :articleTypeId AND (t.name = a.type OR t.code = a.type)))
              AND (:bin IS NULL OR :bin = '' OR LOWER(COALESCE(p.binLocation, '')) LIKE LOWER(CONCAT('%', CAST(:bin AS String), '%')))
              AND (:q IS NULL OR :q = '' OR LOWER(CONCAT(COALESCE(a.type, ''), ' ', COALESCE(a.marque, ''), ' ', COALESCE(a.model, ''))) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(a.name, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%'))
                   OR LOWER(COALESCE(a.code, '')) LIKE LOWER(CONCAT('%', CAST(:q AS String), '%')))
            GROUP BY p.stockState
            """)
    List<Object[]> summarizeByState(
            @Param("agencyId") Long agencyId,
            @Param("q") String q,
            @Param("articleTypeId") Long articleTypeId,
            @Param("bin") String bin);

    List<WarehouseStockPosition> findByAgencyIdAndFrozenByCountId(Long agencyId, Long countId);
}
