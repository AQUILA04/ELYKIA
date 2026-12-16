package com.optimize.elykia.core.repository;

import com.optimize.elykia.core.entity.article.ArticleWarehouseReservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ArticleWarehouseReservationRepository extends JpaRepository<ArticleWarehouseReservation, Long> {

    List<ArticleWarehouseReservation> findByArticleIdAndQuantityGreaterThanOrderByReservedAtAscIdAsc(
            Long articleId, int quantity);

    Optional<ArticleWarehouseReservation> findFirstByArticleIdAndSourceTypeAndSourceIdAndQuantityGreaterThan(
            Long articleId, String sourceType, Long sourceId, int quantity);

    Optional<ArticleWarehouseReservation> findFirstByArticleIdAndSourceTypeAndQuantityGreaterThan(
            Long articleId, String sourceType, int quantity);
}
