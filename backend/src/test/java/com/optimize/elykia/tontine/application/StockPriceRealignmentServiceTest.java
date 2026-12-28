package com.optimize.elykia.tontine.application;

import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.inventory.event.ArticlePriceChangedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class StockPriceRealignmentServiceTest {

    @Mock
    private CommercialStockFacade commercialStockFacade;

    private StockPriceRealignmentService service;

    @BeforeEach
    void setUp() {
        service = new StockPriceRealignmentService(
                commercialStockFacade,
                java.time.Clock.fixed(java.time.Instant.parse("2026-12-28T08:00:00Z"), java.time.ZoneId.of("Africa/Lome")));
    }

    @Test
    void buildComment_containsOldNewPriceAndActor() {
        String comment = StockPriceRealignmentService.buildComment(
                "commercial", 1000, 1200, "gest.1", java.time.LocalDate.of(2026, 12, 28));
        assertTrue(comment.contains("ancien: 1000"));
        assertTrue(comment.contains("nouveau: 1200"));
        assertTrue(comment.contains("gest.1"));
        assertTrue(comment.contains("commercial"));
    }

    @Test
    void realign_commercialSync_revaluesCreditPositions() {
        ArticlePriceChangedEvent event = new ArticlePriceChangedEvent(
                5L, 200, 200, 300, 350, true, false, "gest.prix");

        service.realign(event);

        verify(commercialStockFacade).realignSalePrices(eq(5L), eq(StockActivityType.CREDIT), isNull(), eq(350.0), eq("gest.prix"));
        verify(commercialStockFacade, never()).realignSalePrices(eq(5L), eq(StockActivityType.TONTINE), isNull(), eq(200.0), eq("gest.prix"));
    }

    @Test
    void realign_tontineSync_revaluesTontinePositions() {
        ArticlePriceChangedEvent event = new ArticlePriceChangedEvent(
                7L, 200, 250, 300, 300, false, true, "gest.prix");

        service.realign(event);

        verify(commercialStockFacade).realignSalePrices(eq(7L), eq(StockActivityType.TONTINE), isNull(), eq(250.0), eq("gest.prix"));
        verify(commercialStockFacade, never()).realignSalePrices(eq(7L), eq(StockActivityType.CREDIT), isNull(), eq(300.0), eq("gest.prix"));
    }
}
