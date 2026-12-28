package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineStock;
import com.optimize.elykia.sale.domain.StockOperation;
import com.optimize.elykia.tontine.domain.TontineStockMovementType;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockPositionView;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineStockServiceTest {

    @Mock
    private TontineStockRepository tontineStockRepository;
    @Mock
    private UserService userService;
    @Mock
    private TontineStockMovementService tontineStockMovementService;
    @Mock
    private CommercialStockFacade commercialStockFacade;
    @InjectMocks
    private TontineStockService service;

    @BeforeEach
    void injectFacade() {
        service.setCommercialStockFacade(commercialStockFacade);
        service.setClock(java.time.Clock.fixed(
                java.time.Instant.parse("2026-12-28T08:00:00Z"),
                java.time.ZoneId.of("Africa/Lome")));
    }

    @Test
    void validateTontineStockAvailability_rejectsEveryArticleMissingOrInsufficient() {
        // Given
        CreditArticles missingArticle = missingCreditArticle(1L, "Réfrigérateur");
        CreditArticles insufficientArticle = namedCreditArticle(2L, 5, "Téléviseur");
        when(tontineStockRepository.getArticleForCommercial(1L, "collector.a")).thenReturn(null);
        when(tontineStockRepository.getArticleForCommercial(2L, "collector.a"))
                .thenReturn(stock(12L, "collector.a", 2L, "Téléviseur", 4));

        // When / Then
        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.validateTontineStockAvailability(
                        List.of(missingArticle, insufficientArticle), "collector.a"));
        assertEquals("Stock tontine insuffisant pour l'article Réfrigérateur, Téléviseur — faites une demande de stock tontine avant la remise",
                exception.getMessage());
    }

    @Test
    void updateArticleStock_addsQuantityAndPersistsUpdatedStock() {
        // Given
        CreditArticles creditArticle = creditArticle(1L, 3);
        TontineStock existingStock = stock(12L, "collector.a", 1L, "Réfrigérateur", 5);
        when(tontineStockRepository.getArticleForCommercial(1L, "collector.a")).thenReturn(existingStock);
        when(tontineStockRepository.saveAndFlush(existingStock)).thenReturn(existingStock);

        // When
        TontineStock result = service.updateArticleStock(creditArticle, "collector.a", StockOperation.ADD);

        // Then
        assertEquals(8, result.getAvailableQuantity());
        assertEquals(8, result.getTotalQuantity());
        verify(tontineStockRepository).saveAndFlush(existingStock);
    }

    @Test
    void getStock_returnsOnlyPositiveAvailableQuantityForCurrentYear() {
        CommercialStockPositionView available = new CommercialStockPositionView(
                12L, "collector.a", 1L, StockActivityType.TONTINE, 2, 800.0, 1500.0, List.of());
        CommercialStockPositionView depleted = new CommercialStockPositionView(
                13L, "collector.a", 2L, StockActivityType.TONTINE, 0, 800.0, 1500.0, List.of());
        when(commercialStockFacade.getPositions("collector.a", StockActivityType.TONTINE, true))
                .thenReturn(List.of(available, depleted));
        when(commercialStockFacade.availableForSale("collector.a", 1L, StockActivityType.TONTINE)).thenReturn(2);
        when(commercialStockFacade.availableForSale("collector.a", 2L, StockActivityType.TONTINE)).thenReturn(0);

        List<TontineStock> result = service.getStock("collector.a");

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getArticleId());
        assertEquals(2, result.get(0).getAvailableQuantity());
        verify(commercialStockFacade).getPositions("collector.a", StockActivityType.TONTINE, true);
    }

    @Test
    void deductTontineStockForDelivery_updatesStockLinksCreditArticleAndRecordsMovement() {
        // Given
        CreditArticles creditArticle = creditArticle(1L, 2);
        TontineStock existingStock = stock(12L, "collector.a", 1L, "Réfrigérateur", 5);
        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(44L);
        delivery.setReference("LIV-2026-08-0001");
        when(tontineStockRepository.getArticleForCommercial(1L, "collector.a")).thenReturn(existingStock);
        when(tontineStockRepository.saveAndFlush(existingStock)).thenReturn(existingStock);

        // When
        service.deductTontineStockForDelivery(
                List.of(creditArticle), "collector.a", 90L, "CR-2026-0001", delivery);

        // Then
        assertEquals(3, existingStock.getAvailableQuantity());
        assertEquals(2, existingStock.getDistributedQuantity());
        verify(creditArticle).setTontineItemId(12L);
        verify(tontineStockMovementService).record(
                12L, 90L, "CR-2026-0001", null, null, null, 44L, "LIV-2026-08-0001",
                "collector.a", 1L, "Réfrigérateur", TontineStockMovementType.TONTINE_DELIVERY, 5, 2, 3);
    }

    private CreditArticles namedCreditArticle(Long articleId, int quantity, String commercialName) {
        Articles article = mock(Articles.class);
        when(article.getCommercialName()).thenReturn(commercialName);
        CreditArticles creditArticle = creditArticle(articleId, quantity);
        when(creditArticle.getArticles()).thenReturn(article);
        return creditArticle;
    }

    private CreditArticles missingCreditArticle(Long articleId, String commercialName) {
        Articles article = mock(Articles.class);
        when(article.getCommercialName()).thenReturn(commercialName);
        CreditArticles creditArticle = mock(CreditArticles.class);
        when(creditArticle.getArticlesId()).thenReturn(articleId);
        when(creditArticle.getArticles()).thenReturn(article);
        return creditArticle;
    }

    private CreditArticles creditArticle(Long articleId, int quantity) {
        CreditArticles creditArticle = mock(CreditArticles.class);
        when(creditArticle.getArticlesId()).thenReturn(articleId);
        when(creditArticle.getQuantity()).thenReturn(quantity);
        return creditArticle;
    }

    private TontineStock stock(Long id, String commercial, Long articleId, String articleName, int availableQuantity) {
        TontineStock stock = new TontineStock();
        stock.setId(id);
        stock.setCommercial(commercial);
        stock.setArticleId(articleId);
        stock.setArticleName(articleName);
        stock.setYear(2026);
        stock.setTotalQuantity(availableQuantity);
        stock.setAvailableQuantity(availableQuantity);
        stock.setDistributedQuantity(0);
        stock.setQuantityReturned(0);
        stock.setWeightedAverageUnitPrice(0.0);
        return stock;
    }
}
