package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.sale.web.dto.ArticleOrderSummaryDto;
import com.optimize.elykia.sale.domain.OrderItem;
import com.optimize.elykia.sale.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OrderItemRepository extends GenericRepository<OrderItem, Long> {

    @Query("SELECT new com.optimize.elykia.sale.web.dto.ArticleOrderSummaryDto(oi.article, SUM(oi.quantity)) " +
           "FROM OrderItem oi WHERE oi.order.status = :status GROUP BY oi.article")
    Page<ArticleOrderSummaryDto> findAggregatedByArticleAndStatus(@Param("status") OrderStatus status, Pageable pageable);

    @Query("SELECT new com.optimize.elykia.sale.web.dto.ArticleOrderSummaryDto(oi.article, SUM(oi.quantity)) " +
           "FROM OrderItem oi WHERE oi.order.status = :status GROUP BY oi.article")
    List<ArticleOrderSummaryDto> findAggregatedByArticleAndStatus(@Param("status") OrderStatus status);

    @Query("SELECT new com.optimize.elykia.sale.web.dto.ArticleOrderSummaryDto(oi.article, SUM(oi.quantity)) " +
           "FROM OrderItem oi WHERE oi.order.status = :status AND oi.order.client.collector = :commercialUsername GROUP BY oi.article")
    Page<ArticleOrderSummaryDto> findAggregatedByArticleAndStatusAndCommercial(@Param("status") OrderStatus status,
                                                                             @Param("commercialUsername") String commercialUsername,
                                                                             Pageable pageable);

    /** Lignes des commandes dans ce statut. Le stock magasin se lit à part, jamais sur l'article. */
    @Query("SELECT oi FROM OrderItem oi JOIN FETCH oi.order JOIN FETCH oi.article WHERE oi.order.status = :status")
    List<OrderItem> findLinesByOrderStatus(@Param("status") OrderStatus status);
}
