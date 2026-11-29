package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.inventory.domain.ArticleStockLot;
import com.optimize.elykia.inventory.domain.ArticleStockLotStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ArticleStockLotRepository extends GenericRepository<ArticleStockLot, Long> {

    @Query("""
            SELECT l FROM ArticleStockLot l
            WHERE l.article.id = :articleId
              AND l.status = :status
              AND l.quantityRemaining > 0
            ORDER BY l.entryDate ASC, l.id ASC
            """)
    List<ArticleStockLot> findOpenLotsForArticleOrderByFifo(
            @Param("articleId") Long articleId,
            @Param("status") ArticleStockLotStatus status);

    @Query("""
            SELECT COALESCE(SUM(l.quantityRemaining * l.unitPurchasePrice), 0)
            FROM ArticleStockLot l
            WHERE l.article.id = :articleId
              AND l.quantityRemaining > 0
            """)
    Double sumRemainingValuationByArticleId(@Param("articleId") Long articleId);

    @Query("""
            SELECT COALESCE(SUM(l.quantityRemaining), 0)
            FROM ArticleStockLot l
            WHERE l.article.id = :articleId
              AND l.quantityRemaining > 0
            """)
    Integer sumRemainingQuantityByArticleId(@Param("articleId") Long articleId);

    @Query("""
            SELECT COALESCE(SUM(l.quantityRemaining * l.unitPurchasePrice), 0)
            FROM ArticleStockLot l
            WHERE l.quantityRemaining > 0
            """)
    Double sumTotalRemainingValuation();

    @Query("""
            SELECT COALESCE(SUM(a.creditSalePrice * l.quantityRemaining), 0)
            FROM ArticleStockLot l
            JOIN l.article a
            WHERE l.quantityRemaining > 0
            """)
    Double sumCreditSaleValuationFromLots();

    @Query("""
            SELECT COALESCE(SUM(a.sellingPrice * l.quantityRemaining), 0)
            FROM ArticleStockLot l
            JOIN l.article a
            WHERE l.quantityRemaining > 0
            """)
    Double sumSellingSaleValuationFromLots();

    boolean existsByArticleId(Long articleId);

    long countByArticleId(Long articleId);

    java.util.Optional<ArticleStockLot> findByStockReceptionItemId(Long stockReceptionItemId);

    @Query("""
            SELECT l FROM ArticleStockLot l
            WHERE l.article.id = :articleId
              AND (:agencyId IS NULL OR l.agencyId = :agencyId OR l.agencyId IS NULL)
              AND l.status = :status
              AND l.quantityRemaining > 0
            ORDER BY l.entryDate ASC, l.id ASC
            """)
    List<ArticleStockLot> findOpenLotsForArticleAndAgencyOrderByFifo(
            @Param("articleId") Long articleId,
            @Param("agencyId") Long agencyId,
            @Param("status") ArticleStockLotStatus status);

    List<ArticleStockLot> findByParentLotIdOrderByIdAsc(Long parentLotId);

    List<ArticleStockLot> findByArticleIdOrderByEntryDateDescIdDesc(Long articleId);

    @Query("""
            SELECT l FROM ArticleStockLot l
            WHERE l.article.id = :articleId
              AND l.agencyId = :agencyId
              AND l.status = :status
              AND l.quantityRemaining > 0
            ORDER BY l.entryDate ASC, l.id ASC
            """)
    List<ArticleStockLot> findOpenLotsForArticleAndAgencyStrictOrderByFifo(
            @Param("articleId") Long articleId,
            @Param("agencyId") Long agencyId,
            @Param("status") ArticleStockLotStatus status);

    @Query("""
            SELECT COALESCE(SUM(l.quantityRemaining), 0)
            FROM ArticleStockLot l
            WHERE l.article.id = :articleId
              AND l.agencyId = :agencyId
              AND l.status = :status
              AND l.quantityRemaining > 0
            """)
    Integer sumRemainingQuantityByArticleAndAgency(
            @Param("articleId") Long articleId,
            @Param("agencyId") Long agencyId,
            @Param("status") ArticleStockLotStatus status);

    @Query("""
            SELECT COALESCE(SUM(l.quantityRemaining * l.unitPurchasePrice), 0)
            FROM ArticleStockLot l
            WHERE l.article.id = :articleId
              AND l.agencyId = :agencyId
              AND l.status = :status
              AND l.quantityRemaining > 0
            """)
    Double sumRemainingValuationByArticleAndAgency(
            @Param("articleId") Long articleId,
            @Param("agencyId") Long agencyId,
            @Param("status") ArticleStockLotStatus status);

    @Query("""
            SELECT l FROM ArticleStockLot l
            WHERE (:agencyId IS NULL OR l.agencyId = :agencyId)
              AND (:articleId IS NULL OR l.article.id = :articleId)
            ORDER BY l.entryDate DESC, l.id DESC
            """)
    List<ArticleStockLot> findLotsByAgencyAndArticle(
            @Param("agencyId") Long agencyId,
            @Param("articleId") Long articleId);

    /** Lots d'un article dans une agence, paginés en SQL (fiche article, onglet « Lots »). */
    @Query(value = """
            SELECT l FROM ArticleStockLot l
            WHERE l.agencyId = :agencyId AND l.article.id = :articleId
            ORDER BY l.entryDate DESC, l.id DESC
            """,
            countQuery = """
            SELECT COUNT(l) FROM ArticleStockLot l
            WHERE l.agencyId = :agencyId AND l.article.id = :articleId
            """)
    org.springframework.data.domain.Page<ArticleStockLot> pageLotsByAgencyAndArticle(
            @Param("agencyId") Long agencyId,
            @Param("articleId") Long articleId,
            org.springframework.data.domain.Pageable pageable);

    /** Tableau de bord : valeur FIFO des lots ouverts, par agence. */
    @Query("""
            SELECT l.agencyId, COALESCE(SUM(l.quantityRemaining * l.unitPurchasePrice), 0)
            FROM ArticleStockLot l
            WHERE l.status = com.optimize.elykia.inventory.domain.ArticleStockLotStatus.OPEN
              AND l.quantityRemaining > 0
            GROUP BY l.agencyId
            """)
    List<Object[]> openValuationByAgency();
}
