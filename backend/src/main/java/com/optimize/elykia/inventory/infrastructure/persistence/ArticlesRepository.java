package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.inventory.web.dto.StockValuesDto;
import com.optimize.elykia.inventory.domain.Articles;
import jakarta.persistence.LockModeType;
import org.apache.commons.lang3.StringUtils;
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

    Page<Articles> findByStockQuantityEquals(Integer stockQuantity, Pageable pageable);

    List<Articles> findAllByStockQuantity(Integer stockQuantity);

    Page<Articles> findByStockQuantityLessThanEqualAndStockQuantityGreaterThan(Integer stockQuantity, Integer zeroValue,
            Pageable pageable);

    List<Articles> findAllByStockQuantityLessThanEqualAndStockQuantityGreaterThan(Integer stockQuantity,
            Integer zeroValue);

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
        final String searchKeyword = String.format("%%%s%%", keyword.toLowerCase());
        // final String searchKeyword = StringUtils.isAlpha(keyword) ?
        // String.format("%%%s%%", keyword.toLowerCase()) : keyword;

        return (root, query, cb) -> {
            jakarta.persistence.criteria.Predicate p = cb.or(
                    // cb.like(cb.lower(from(root, "household.hin")), searchKeyword),
                    cb.like(cb.lower(root.get("marque")), searchKeyword),
                    cb.like(cb.lower(root.get("name")), searchKeyword),
                    cb.like(cb.lower(root.get("model")), searchKeyword),
                    cb.like(cb.lower(root.get("code")), searchKeyword),
                    cb.like(cb.lower(root.get("type").as(String.class)), searchKeyword));
            if (StringUtils.isNumeric(searchKeyword)) {
                cb.or(p, cb.equal(root.get("purchasePrice"), Double.valueOf(searchKeyword)));
                cb.or(p, cb.equal(root.get("sellingPrice"), Double.valueOf(searchKeyword)));
                cb.or(p, cb.equal(root.get("creditSalePrice"), Double.valueOf(searchKeyword)));
            }
            return cb.and(p, cb.notEqual(root.get("state"), State.DELETED));
        };

    }

    default Specification<Articles> getElasticsearchEnabledCriteria(String keyword) {
        final String searchKeyword = String.format("%%%s%%", keyword.toLowerCase());
        return (root, query, cb) -> {
            jakarta.persistence.criteria.Predicate p = cb.or(
                    cb.like(cb.lower(root.get("marque")), searchKeyword),
                    cb.like(cb.lower(root.get("name")), searchKeyword),
                    cb.like(cb.lower(root.get("model")), searchKeyword),
                    cb.like(cb.lower(root.get("code")), searchKeyword),
                    cb.like(cb.lower(root.get("type").as(String.class)), searchKeyword));
            if (StringUtils.isNumeric(searchKeyword)) {
                cb.or(p, cb.equal(root.get("purchasePrice"), Double.valueOf(searchKeyword)));
                cb.or(p, cb.equal(root.get("sellingPrice"), Double.valueOf(searchKeyword)));
                cb.or(p, cb.equal(root.get("creditSalePrice"), Double.valueOf(searchKeyword)));
            }
            return cb.and(p, cb.equal(root.get("state"), State.ENABLED));
        };

    }

    @Query("""
            SELECT new com.optimize.elykia.inventory.web.dto.StockValuesDto(
                   SUM(a.purchasePrice * a.stockQuantity),
                   SUM(a.creditSalePrice * a.stockQuantity),
                   SUM(a.sellingPrice * a.stockQuantity)
            )
            FROM Articles a
            """)
    // Le type de retour n'est plus Object[], mais directement notre DTO
    StockValuesDto getDetailedStockValues();

    long countByStockQuantityGreaterThan(int quantity);

    // AJOUTS POUR BI DASHBOARD
    long countByStockQuantityEquals(int quantity);

    long countByStockQuantityLessThanEqualAndStockQuantityGreaterThan(int max, int min);

    @Query("""
            SELECT COUNT(a) FROM Articles a
            WHERE a.stockQuantity > 0
              AND a.reorderPoint IS NOT NULL
              AND a.stockQuantity <= a.reorderPoint
            """)
    long countLowStockByReorderPoint();

    @Query("""
            SELECT a FROM Articles a
            WHERE a.stockQuantity > 0
              AND a.reorderPoint IS NOT NULL
              AND a.stockQuantity <= a.reorderPoint
            ORDER BY a.stockQuantity ASC, a.marque ASC, a.model ASC
            """)
    List<Articles> findLowStockByReorderPoint();

    @Query("""
            SELECT a FROM Articles a
            WHERE a.stockQuantity = 0
            ORDER BY a.marque ASC, a.model ASC
            """)
    List<Articles> findOutOfStock();

    @Query("SELECT AVG(a.stockTurnoverRate) FROM Articles a")
    Double getAverageTurnoverRate();

    @Query("""
            SELECT a FROM Articles a
            WHERE lower(a.name) LIKE lower(concat('%', :q, '%'))
               OR lower(a.marque) LIKE lower(concat('%', :q, '%'))
               OR lower(a.model) LIKE lower(concat('%', :q, '%'))
               OR lower(coalesce(a.code, '')) LIKE lower(concat('%', :q, '%'))
            ORDER BY a.name
            """)
    List<Articles> searchByLabel(@Param("q") String query, Pageable pageable);

}
