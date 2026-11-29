package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.web.dto.FifoConsumptionResult;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.ArticleStockLot;
import com.optimize.elykia.inventory.domain.StockReceptionItem;
import com.optimize.elykia.inventory.domain.ArticleStockLotMovementType;
import com.optimize.elykia.inventory.domain.ArticleStockLotSourceType;
import com.optimize.elykia.inventory.domain.ArticleStockLotStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleStockLotConsumptionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleStockLotRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionItemRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FifoStockValuationServiceTest {

    @Mock
    private ArticleStockLotRepository lotRepository;

    @Mock
    private ArticleStockLotConsumptionRepository consumptionRepository;

    @Mock
    private ArticlesRepository articlesRepository;

    @Mock
    private StockReceptionItemRepository stockReceptionItemRepository;

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private FifoStockValuationService fifoStockValuationService;

    private Articles article;

    @BeforeEach
    void setUp() {
        article = new Articles(1L);
        article.setStockQuantity(15);
        article.setPurchasePrice(250);
        article.setName("Test");
        article.setMarque("M");
        article.setModel("X");
        article.setType("T");
        lenient().when(articlesRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(article));
        lenient().when(entityManager.contains(any())).thenReturn(false);
    }

    @Test
    void consumeUsesFifoOrder() {
        var lot1 = buildLot(1L, 10, 200.0);
        var lot2 = buildLot(2L, 5, 250.0);

        when(lotRepository.findOpenLotsForArticleOrderByFifo(eq(1L), any()))
                .thenReturn(new ArrayList<>(List.of(lot1, lot2)));
        when(lotRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        FifoConsumptionResult result = fifoStockValuationService.consume(
                article,
                12,
                ArticleStockLotMovementType.WAREHOUSE_RELEASE,
                "STOCK_REQUEST",
                99L);

        assertEquals(2500.0, result.getTotalCost());
        assertEquals(0, lot1.getQuantityRemaining());
        assertEquals(3, lot2.getQuantityRemaining());

        ArgumentCaptor<com.optimize.elykia.inventory.domain.ArticleStockLotConsumption> captor =
                ArgumentCaptor.forClass(com.optimize.elykia.inventory.domain.ArticleStockLotConsumption.class);
        verify(consumptionRepository, org.mockito.Mockito.times(2)).save(captor.capture());
        assertEquals(10, captor.getAllValues().get(0).getQuantity());
        assertEquals(2, captor.getAllValues().get(1).getQuantity());
    }

    @Test
    void registerEntryCreatesOpenLot() {
        when(lotRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var lot = fifoStockValuationService.registerEntry(
                article, 5, 200.0, ArticleStockLotSourceType.STOCK_RECEPTION, null, null);

        assertEquals(5, lot.getQuantityInitial());
        assertEquals(5, lot.getQuantityRemaining());
        assertEquals(200.0, lot.getUnitPurchasePrice());
    }

    @Test
    void consumeFailsWhenStockAndLotsAreBothShort() {
        article.setStockQuantity(3);
        when(lotRepository.findOpenLotsForArticleOrderByFifo(eq(1L), any()))
                .thenReturn(List.of(buildLot(1L, 3, 200.0)));

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> fifoStockValuationService.consume(
                        article,
                        5,
                        ArticleStockLotMovementType.WAREHOUSE_RELEASE,
                        "STOCK_REQUEST",
                        1L));

        assertTrue(ex.getMessage().contains("manque 2"));
    }

    @Test
    void alignLotsForAgencyPosition_valuesUnlottedStockBeforeTheEngineReleasesIt() {
        // La sortie ne complète plus les lots d'elle-même : le moteur aligne d'abord les lots de
        // l'agence sur sa position (releaseStockWithFifo), au prix d'achat de l'article.
        article.setPurchasePrice(80.0);
        when(lotRepository.sumRemainingQuantityByArticleAndAgency(1L, 4L, ArticleStockLotStatus.OPEN)).thenReturn(3);
        when(lotRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        fifoStockValuationService.alignLotsForAgencyPosition(4L, article, 22, "STOCK_REQUEST", 77L);

        ArgumentCaptor<ArticleStockLot> captor = ArgumentCaptor.forClass(ArticleStockLot.class);
        verify(lotRepository).save(captor.capture());
        ArticleStockLot gap = captor.getValue();
        assertEquals(19, gap.getQuantityInitial());
        assertEquals(19, gap.getQuantityRemaining());
        assertEquals(80.0, gap.getUnitPurchasePrice());
        assertEquals(4L, gap.getAgencyId());
        assertEquals(ArticleStockLotSourceType.INVENTORY_ADJUSTMENT, gap.getSourceType());
    }

    @Test
    void resolveOpeningUnitPriceFallsBackToLastValidatedReception() {
        article.setPurchasePrice(0);
        StockReceptionItem receptionItem = new StockReceptionItem();
        receptionItem.setUnitPrice(175.0);
        when(stockReceptionItemRepository
                .findValidatedWithPositiveUnitPriceByArticleIdOrderByReceptionDateDesc(1L))
                .thenReturn(List.of(receptionItem));

        assertEquals(175.0, fifoStockValuationService.resolveOpeningUnitPrice(article));
    }

    private static com.optimize.elykia.inventory.domain.ArticleStockLot buildLot(Long id, int remaining, double price) {
        var lot = new com.optimize.elykia.inventory.domain.ArticleStockLot();
        lot.setId(id);
        lot.setQuantityInitial(remaining);
        lot.setQuantityRemaining(remaining);
        lot.setUnitPurchasePrice(price);
        return lot;
    }
}
