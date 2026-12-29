package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.inventory.web.dto.StockValuesDto;
import com.optimize.elykia.inventory.domain.Articles;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ArticlesRepository extends GenericRepository<Articles, Long> {

    Optional<Articles> findByName(String name);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Articles a WHERE a.id = :id")
    Optional<Articles> findByIdForUpdate(@Param("id") Long id);

    default Page<Articles> elasticsearch(String keyword, Pageable pageable) {
        return findAll(getElasticsearchCriteria(keyword), pageable);
    }

    default Page<Articles> elasticsearchEnabled(String keyword, Pageable pageable) {
        return findAll(getElasticsearchEnabledCriteria(keyword), pageable);
    }

    /**
     * Projection en lecture seule des positions magasin (somme de toutes les agences) sur les colonnes
     * historiques {@code articles.stock_quantity} / {@code reserved_quantity}. Seul le moteur de stock l'appelle.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE articles SET
              stock_quantity = (SELECT COALESCE(SUM(p.on_hand_quantity), 0) FROM warehouse_stock_position p WHERE p.article_id = :articleId),
              reserved_quantity = (SELECT COALESCE(SUM(p.reserved_quantity), 0) FROM warehouse_stock_position p WHERE p.article_id = :articleId)
            WHERE id = :articleId
            """, nativeQuery = true)
    void refreshStockProjection(@org.springframework.data.repository.query.Param("articleId") Long articleId);

    /** Recalcule la projection pour tous les articles (démarrage, réparation). */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE articles a SET
              stock_quantity = COALESCE((SELECT SUM(p.on_hand_quantity) FROM warehouse_stock_position p WHERE p.article_id = a.id), 0),
              reserved_quantity = COALESCE((SELECT SUM(p.reserved_quantity) FROM warehouse_stock_position p WHERE p.article_id = a.id), 0)
            """, nativeQuery = true)
    int refreshAllStockProjections();

    default Specification<Articles> getElasticsearchCriteria(String keyword) {
        return (root, query, cb) -> cb.and(
                labelMatches(root, cb, keyword),
                cb.notEqual(root.get("state"), State.DELETED));
    }

    default Specification<Articles> getElasticsearchEnabledCriteria(String keyword) {
        return (root, query, cb) -> cb.and(
                labelMatches(root, cb, keyword),
                cb.equal(root.get("state"), State.ENABLED));
    }

    /**
     * Le libellé affiché est {@code TYPE: MARQUE MODELE}. Chaque mot de la saisie doit apparaître
     * dans le type, la marque, le modèle, le nom ou le code, pour que ce libellé retrouve l'article.
     */
    private static jakarta.persistence.criteria.Predicate labelMatches(
            jakarta.persistence.criteria.Root<Articles> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            String keyword) {
        String normalized = keyword == null ? "" : keyword.trim().replace(':', ' ').replaceAll("\\s+", " ").toLowerCase();
        if (normalized.isBlank()) {
            return cb.conjunction();
        }
        jakarta.persistence.criteria.Predicate allTokens = cb.conjunction();
        for (String token : normalized.split(" ")) {
            String like = "%" + token + "%";
            allTokens = cb.and(allTokens, cb.or(
                    cb.like(cb.lower(root.get("marque")), like),
                    cb.like(cb.lower(root.get("name")), like),
                    cb.like(cb.lower(root.get("model")), like),
                    cb.like(cb.lower(cb.coalesce(root.get("code"), "")), like),
                    cb.like(cb.lower(root.get("type").as(String.class)), like)));
        }
        return allTokens;
    }

    /** Valorisation du stock physique, lu sur les positions magasin ({@code agencyId = -1} : toutes les agences). */
    @Query("""
            SELECT new com.optimize.elykia.inventory.web.dto.StockValuesDto(
                   SUM(a.purchasePrice * p.onHandQuantity),
                   SUM(a.creditSalePrice * p.onHandQuantity),
                   SUM(a.sellingPrice * p.onHandQuantity)
            )
            FROM Articles a, WarehouseStockPosition p
            WHERE p.articleId = a.id
              AND (:agencyId = -1 OR p.agencyId = :agencyId)
            """)
    StockValuesDto getDetailedStockValues(@org.springframework.data.repository.query.Param("agencyId") Long agencyId);

    /** Disponible magasin (physique moins réservé) d'un article {@code a}. */
    String WAREHOUSE_AVAILABLE = """
            (SELECT COALESCE(SUM(p.onHandQuantity - p.reservedQuantity), 0) FROM WarehouseStockPosition p
              WHERE p.articleId = a.id AND (:agencyId = -1 OR p.agencyId = :agencyId))
            """;

    @Query("SELECT a FROM Articles a WHERE " + WAREHOUSE_AVAILABLE + " <= 0")
    Page<Articles> pageOutOfStock(@Param("agencyId") Long agencyId, Pageable pageable);

    @Query("SELECT a FROM Articles a WHERE " + WAREHOUSE_AVAILABLE + " > 0 AND " + WAREHOUSE_AVAILABLE + " <= :max")
    Page<Articles> pageAvailableAtMost(@Param("max") long max, @Param("agencyId") Long agencyId, Pageable pageable);

    @Query("SELECT a FROM Articles a WHERE " + WAREHOUSE_AVAILABLE + " > 0 AND " + WAREHOUSE_AVAILABLE + " <= :max")
    List<Articles> listAvailableAtMost(@Param("max") long max, @Param("agencyId") Long agencyId);

    @Query("SELECT COUNT(a) FROM Articles a WHERE " + WAREHOUSE_AVAILABLE + " > 0")
    long countInStock(@org.springframework.data.repository.query.Param("agencyId") Long agencyId);

    @Query("SELECT COUNT(a) FROM Articles a WHERE " + WAREHOUSE_AVAILABLE + " <= 0")
    long countOutOfStock(@org.springframework.data.repository.query.Param("agencyId") Long agencyId);

    // AJOUTS POUR BI DASHBOARD
    @Query("SELECT COUNT(a) FROM Articles a WHERE a.reorderPoint IS NOT NULL AND "
            + WAREHOUSE_AVAILABLE + " > 0 AND " + WAREHOUSE_AVAILABLE + " <= a.reorderPoint")
    long countLowStockByReorderPoint(@org.springframework.data.repository.query.Param("agencyId") Long agencyId);

    @Query("SELECT a FROM Articles a WHERE a.reorderPoint IS NOT NULL AND "
            + WAREHOUSE_AVAILABLE + " > 0 AND " + WAREHOUSE_AVAILABLE + " <= a.reorderPoint"
            + " ORDER BY a.marque ASC, a.model ASC")
    List<Articles> findLowStockByReorderPoint(@org.springframework.data.repository.query.Param("agencyId") Long agencyId);

    @Query("SELECT a FROM Articles a WHERE " + WAREHOUSE_AVAILABLE + " <= 0 ORDER BY a.marque ASC, a.model ASC")
    List<Articles> findOutOfStock(@org.springframework.data.repository.query.Param("agencyId") Long agencyId);

    @Query("SELECT AVG(a.stockTurnoverRate) FROM Articles a")
    Double getAverageTurnoverRate();

    @Query("""
            SELECT a FROM Articles a
            WHERE lower(a.name) LIKE lower(concat('%', :q, '%'))
               OR lower(a.marque) LIKE lower(concat('%', :q, '%'))
               OR lower(a.model) LIKE lower(concat('%', :q, '%'))
               OR lower(coalesce(a.code, '')) LIKE lower(concat('%', :q, '%'))
               OR lower(concat(coalesce(a.type, ''), ' ', coalesce(a.marque, ''), ' ', coalesce(a.model, '')))
                    LIKE lower(concat('%', :q, '%'))
            ORDER BY a.name
            """)
    List<Articles> searchByLabel(@Param("q") String query, Pageable pageable);

}
