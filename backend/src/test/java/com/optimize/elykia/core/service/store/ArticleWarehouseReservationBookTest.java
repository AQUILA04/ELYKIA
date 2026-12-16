package com.optimize.elykia.core.service.store;

import com.optimize.elykia.core.dto.ArticleReservationsDto;
import com.optimize.elykia.core.entity.article.ArticleWarehouseReservation;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.repository.ArticleWarehouseReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArticleWarehouseReservationBookTest {

    @Mock
    private ArticleWarehouseReservationRepository repository;

    private ArticleWarehouseReservationBook book;
    private final List<ArticleWarehouseReservation> stored = new ArrayList<>();

    @BeforeEach
    void setUp() {
        book = new ArticleWarehouseReservationBook(repository);
        lenient().when(repository.save(any())).thenAnswer(invocation -> {
            ArticleWarehouseReservation row = invocation.getArgument(0);
            if (row.getId() == null) {
                row.setId((long) stored.size() + 1);
                stored.add(row);
            }
            return row;
        });
    }

    @Test
    void cashSaleHoldIsListedWithItsReference() {
        Articles rice = article(7L, 1);
        when(repository.findFirstByArticleIdAndSourceTypeAndSourceIdAndQuantityGreaterThan(
                eq(7L), eq(ArticleWarehouseReservation.CASH_SALE), eq(56L), eq(0)))
                .thenReturn(Optional.empty());
        when(repository.findByArticleIdAndQuantityGreaterThanOrderByReservedAtAscIdAsc(7L, 0))
                .thenAnswer(invocation -> stored.stream().filter(row -> row.getQuantity() > 0).toList());

        book.hold(rice, 1, new WarehouseReservationSource(
                ArticleWarehouseReservation.CASH_SALE, 56L, "CSH-2026-12-0009", "COM005", "Awa Kofi", "CLIENT"));

        ArticleReservationsDto view = book.list(rice);
        assertEquals(1, view.reservedTotal());
        assertEquals(1, view.lines().size());
        assertEquals(1, view.lines().get(0).quantity());
        assertEquals("Vente comptant", view.lines().get(0).sourceLabel());
        assertEquals("CSH-2026-12-0009", view.lines().get(0).reference());
        assertEquals("COM005", view.lines().get(0).commercial());
        assertEquals("Awa Kofi", view.lines().get(0).clientName());
        assertTrue(view.lines().get(0).attributable());
    }

    @Test
    void releaseRemovesTheCashSaleAndLeavesAnUnknownRemainder() {
        Articles rice = article(7L, 2);
        ArticleWarehouseReservation cash = row(1L, rice, ArticleWarehouseReservation.CASH_SALE, 90L, 1);
        ArticleWarehouseReservation unknown = row(2L, rice, ArticleWarehouseReservation.UNATTRIBUTED, null, 1);
        stored.add(cash);
        stored.add(unknown);
        when(repository.findFirstByArticleIdAndSourceTypeAndSourceIdAndQuantityGreaterThan(anyLong(), any(), anyLong(), anyInt()))
                .thenReturn(Optional.of(cash));

        book.release(rice, 1, new WarehouseReservationSource(
                ArticleWarehouseReservation.CASH_SALE, 90L, "CSH-1", "COM005", "Awa", "CLIENT"));

        assertEquals(0, cash.getQuantity());
        assertEquals(1, unknown.getQuantity());
        assertFalse(ArticleWarehouseReservationBook.label(ArticleWarehouseReservation.UNATTRIBUTED).isBlank());
    }

    private static Articles article(long id, int reserved) {
        Articles article = new Articles();
        article.setId(id);
        article.setReservedQuantity(reserved);
        article.setName("Riz Flore 5kg");
        return article;
    }

    private static ArticleWarehouseReservation row(long id, Articles article, String type, Long sourceId, int quantity) {
        ArticleWarehouseReservation row = new ArticleWarehouseReservation();
        row.setId(id);
        row.setArticle(article);
        row.setSourceType(type);
        row.setSourceId(sourceId);
        row.setQuantity(quantity);
        row.setReference(sourceId == null ? null : "CSH-1");
        return row;
    }
}
