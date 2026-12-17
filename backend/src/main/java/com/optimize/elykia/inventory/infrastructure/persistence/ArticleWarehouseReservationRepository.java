package com.optimize.elykia.inventory.infrastructure.persistence;

import com.optimize.elykia.inventory.domain.ArticleWarehouseReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ArticleWarehouseReservationRepository extends JpaRepository<ArticleWarehouseReservation, Long> {

    List<ArticleWarehouseReservation> findByArticleIdAndQuantityGreaterThanOrderByReservedAtAscIdAsc(
            Long articleId, int quantity);

    List<ArticleWarehouseReservation> findBySourceTypeAndSourceIdAndQuantityGreaterThan(
            String sourceType, Long sourceId, int quantity);

    @Query("SELECT DISTINCT r.articleId FROM ArticleWarehouseReservation r WHERE r.quantity > 0")
    List<Long> findArticleIdsWithOpenLines();
}
