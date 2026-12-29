package com.optimize.elykia.integration;

import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.infrastructure.persistence.OrderItemRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** G11 : les lectures de disponibilité viennent des positions magasin. */
@SpringBootTest
@Transactional
class G11ArticleStockIntegrationTest extends IntegrationTestSupport {

    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private OrderItemRepository orderItemRepository;
    @Autowired private JdbcTemplate jdbc;

    private Long insertArticle(String name, int historicalStockQuantity) {
        return jdbc.queryForObject("""
                INSERT INTO articles (name, marque, model, type, purchase_price, selling_price, credit_sale_price,
                                      stock_quantity, visibility, reg_user_id, date_reg)
                VALUES (?, 'G11', ?, 'G11', 100, 120, 150, ?, 'ENABLED', 'g11', now()) RETURNING id
                """, Long.class, name, name, historicalStockQuantity);
    }

    @Test
    void anArticleWithoutWarehousePositionIsOutOfStockEvenIfTheHistoricalColumnSaysOtherwise() {
        Long article = insertArticle("g11-fantome", 99);

        assertThat(articlesRepository.findOutOfStock(-1L)).extracting(a -> a.getId()).contains(article);
        assertThat(articlesRepository.pageOutOfStock(-1L, PageRequest.of(0, 500)))
                .extracting(a -> a.getId()).contains(article);
        assertThat(articlesRepository.listAvailableAtMost(6, -1L)).extracting(a -> a.getId()).doesNotContain(article);
        // Les autres requêtes doivent au moins être acceptées par PostgreSQL.
        articlesRepository.countInStock(-1L);
        articlesRepository.countOutOfStock(1L);
        articlesRepository.countLowStockByReorderPoint(-1L);
        articlesRepository.findLowStockByReorderPoint(-1L);
        articlesRepository.pageAvailableAtMost(6, -1L, PageRequest.of(0, 5));
        articlesRepository.getDetailedStockValues(-1L);
        orderItemRepository.findLinesByOrderStatus(OrderStatus.ACCEPTED);
    }
}
