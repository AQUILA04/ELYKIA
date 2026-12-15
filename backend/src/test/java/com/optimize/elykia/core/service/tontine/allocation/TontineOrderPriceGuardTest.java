package com.optimize.elykia.core.service.tontine.allocation;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.core.dto.DeliveryItemDto;
import com.optimize.elykia.core.entity.article.ArticlePriceHistory;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.tontine.TontineStock;
import com.optimize.elykia.core.entity.tontine.TontineStockLayer;
import com.optimize.elykia.core.enumaration.ArticlePackagingType;
import com.optimize.elykia.core.enumaration.SalePackMode;
import com.optimize.elykia.core.repository.ArticlePriceHistoryRepository;
import com.optimize.elykia.core.repository.TontineStockLayerRepository;
import com.optimize.elykia.core.repository.TontineStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TontineOrderPriceGuardTest {

    private static final LocalDateTime ORDER_AT = LocalDateTime.of(2026, 12, 11, 15, 25);

    private ArticlePriceHistoryRepository history;
    private TontineStockRepository stocks;
    private TontineStockLayerRepository layers;
    private TontineOrderPriceGuard guard;

    @BeforeEach
    void setUp() {
        history = mock(ArticlePriceHistoryRepository.class);
        stocks = mock(TontineStockRepository.class);
        layers = mock(TontineStockLayerRepository.class);
        guard = new TontineOrderPriceGuard(history, stocks, layers);
        when(history.findByArticle_IdOrderByCreatedDateDesc(any())).thenReturn(List.of());
        when(stocks.findByArticleIdAndCommercialAndYear(any(), any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void acceptsTheCurrentCatalogPriceWithoutAGap() {
        Articles article = article(6000);

        TontineOrderPriceGuard.Accepted accepted = guard.accept(article, line(6000), ORDER_AT, "COM005");

        assertEquals(6000, accepted.phoneLineAmount());
        assertEquals(6000, accepted.catalogPrice());
        assertEquals(0, accepted.catalogPriceGap());
    }

    @Test
    void acceptsAPriceFromThePreviousFourteenDaysAndRecordsTheCatalogGap() {
        Articles article = article(6000);
        ArticlePriceHistory change = new ArticlePriceHistory(article, 0, 5500, 0, 0, 6000, 0);
        change.setCreatedDate(LocalDateTime.of(2026, 12, 2, 10, 0));
        when(history.findByArticle_IdOrderByCreatedDateDesc(221L)).thenReturn(List.of(change));

        TontineOrderPriceGuard.Accepted accepted = guard.accept(article, line(5500), ORDER_AT, "COM005");

        assertEquals(5500, accepted.phoneUnitPrice());
        assertEquals(5500, accepted.phoneLineAmount());
        assertEquals(6000, accepted.catalogPrice());
        assertEquals(500, accepted.catalogPriceGap());
    }

    @Test
    void acceptsATontineLotPrice() {
        Articles article = article(2500);
        TontineStock stock = new TontineStock();
        stock.setId(9L);
        when(stocks.findByArticleIdAndCommercialAndYear(221L, "COM005", 2026)).thenReturn(Optional.of(stock));
        TontineStockLayer layer = new TontineStockLayer();
        layer.setUnitSalePrice(750.0);
        layer.setQuantityRemaining(4);
        when(layers.findByTontineStockIdOrderByIdAsc(9L)).thenReturn(List.of(layer));

        TontineOrderPriceGuard.Accepted accepted = guard.accept(article, line(750), ORDER_AT, "COM005");

        assertEquals(750, accepted.phoneLineAmount());
        assertEquals(1750, accepted.catalogPriceGap());
    }

    @Test
    void keepsTheStoredPriceOfAnUnchangedLineEvenWhenHistoryDoesNotContainIt() {
        Articles article = article(4000);
        DeliveryItemDto line = line(3700);
        line.setQuantity(3);

        TontineOrderPriceGuard.Accepted accepted = guard.accept(article, line, ORDER_AT, "COM005", 3700.0);

        assertEquals(3700, accepted.phoneUnitPrice());
        assertEquals(11100, accepted.phoneLineAmount());
        assertEquals(3, accepted.quantity());
        assertEquals(4000, accepted.catalogPrice());
        assertEquals(300, accepted.catalogPriceGap());
    }

    @Test
    void stillRejectsAChangedPriceThatTheHistoryDoesNotKnow() {
        Articles article = article(4000);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> guard.accept(article, line(3600), ORDER_AT, "COM005", 3700.0));

        assertTrue(ex.getMessage().contains("ne correspond pas"));
    }

    @Test
    void stillChecksANewLine() {
        Articles article = article(4000);

        assertThrows(CustomValidationException.class,
                () -> guard.accept(article, line(3700), ORDER_AT, "COM005", null));
    }

    @Test
    void acceptsAQuantityChangeWhenTheStoredPriceStays() {
        Articles article = article(4000);
        DeliveryItemDto line = line(3700);
        line.setQuantity(9);

        TontineOrderPriceGuard.Accepted accepted = guard.accept(article, line, ORDER_AT, "COM005", 3700.0);

        assertEquals(9, accepted.quantity());
        assertEquals(33300, accepted.phoneLineAmount());
    }

    @Test
    void sameStoredOfferMatchesArticleAndPack() {
        DeliveryItemDto unit = line(3700);
        assertTrue(TontineOrderPriceGuard.sameStoredOffer(221L, SalePackMode.UNIT, 1, unit));

        DeliveryItemDto wholesale = line(18000);
        wholesale.setSalePackMode(SalePackMode.WHOLESALE);
        wholesale.setUnitsPerPack(12);
        assertTrue(TontineOrderPriceGuard.sameStoredOffer(221L, SalePackMode.WHOLESALE, 12, wholesale));
        assertTrue(!TontineOrderPriceGuard.sameStoredOffer(221L, SalePackMode.UNIT, 1, wholesale));
    }

    @Test
    void rejectsAPriceThatIsNeitherCatalogNorRecentHistoryNorALot() {
        Articles article = article(6000);
        ArticlePriceHistory old = new ArticlePriceHistory(article, 0, 1000, 0, 0, 2000, 0);
        old.setCreatedDate(LocalDateTime.of(2026, 10, 1, 8, 0));
        when(history.findByArticle_IdOrderByCreatedDateDesc(eq(221L))).thenReturn(List.of(old));

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> guard.accept(article, line(1000), ORDER_AT, "COM005"));

        assertTrue(ex.getMessage().contains("ne correspond pas"));
        assertTrue(ex.getMessage().contains("14"));
        assertTrue(!ex.getMessage().contains("plafond"));
    }

    @Test
    void halfOfAnEvenCartonIsHalfTheCartonEvenWhenTheHalfColumnIsEmpty() {
        Articles article = carton(50, 400, 18_000, 9_000);
        DeliveryItemDto line = line(9_000);
        line.setSalePackMode(SalePackMode.HALF_WHOLESALE);
        line.setPackCount(1);
        line.setQuantity(25);
        line.setUnitsPerPack(1);

        TontineOrderPriceGuard.Accepted accepted = guard.accept(article, line, ORDER_AT, "COM005");

        assertEquals(25, accepted.unitsPerPack());
        assertEquals(25, accepted.quantity());
        assertEquals(9_000, accepted.phoneLineAmount());
        assertEquals(SalePackMode.HALF_WHOLESALE, accepted.mode());
    }

    @Test
    void rejectsAHalfPackWhenTheArticleHasNone() {
        Articles article = article(400);
        DeliveryItemDto line = line(9_000);
        line.setSalePackMode(SalePackMode.HALF_WHOLESALE);
        line.setPackCount(1);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> guard.accept(article, line, ORDER_AT, "COM005"));

        assertTrue(ex.getMessage().contains("demi-gros"));
    }

    @Test
    void phoneLineAmountUsesThePackCountForAWholesaleOffer() {
        DeliveryItemDto line = line(5500);
        line.setSalePackMode(SalePackMode.WHOLESALE);
        line.setPackCount(2);
        line.setQuantity(24);
        line.setUnitsPerPack(12);

        assertEquals(11000, TontineOrderPriceGuard.phoneLineAmount(line));
    }

    private static Articles carton(int units, double unitPrice, double wholesale, double half) {
        Articles article = article(unitPrice);
        article.setPackagingType(ArticlePackagingType.CARTON);
        article.setUnitsPerPackage(units);
        article.setUnitsPerHalfPackage(null);
        article.setWholesaleSalePrice(wholesale);
        article.setHalfWholesaleSalePrice(half);
        return article;
    }

    private static Articles article(double sellingPrice) {
        Articles article = new Articles(221L);
        article.setSellingPrice(sellingPrice);
        article.setType("YADAH");
        article.setMarque("Soin");
        article.setModel("250 ml");
        return article;
    }

    private static DeliveryItemDto line(double unitPrice) {
        DeliveryItemDto line = new DeliveryItemDto();
        line.setArticleId(221L);
        line.setQuantity(1);
        line.setUnitPrice(unitPrice);
        line.setSalePackMode(SalePackMode.UNIT);
        return line;
    }
}
