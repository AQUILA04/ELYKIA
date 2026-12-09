package com.optimize.elykia.tontine.application;

import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.SaleLinePricing;
import com.optimize.elykia.tontine.domain.StockTontineRequest;
import com.optimize.elykia.tontine.domain.StockTontineRequestItem;
import com.optimize.elykia.tontine.domain.TontineStock;
import com.optimize.elykia.inventory.domain.SalePackMode;
import com.optimize.elykia.tontine.domain.TontineStockMovementType;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineStockRepository;
import com.optimize.elykia.tontine.application.TontineStockMovementService;
import com.optimize.elykia.tontine.domain.TontineStockRequestSlices;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Un article livré sur plusieurs lignes (conditionnements) reste une seule ligne de stock tontine, en unités. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TontineStockServiceMultiPackTest {

    @Mock
    private TontineStockRepository repository;
    @Mock
    private UserService userService;
    @Mock
    private TontineStockMovementService movementService;

    @Test
    void severalPacksOfOneArticleFeedOneStockLineWithWeightedPrice() {
        when(repository.findByArticleIdAndCommercialAndYear(anyLong(), anyString(), anyInt())).thenReturn(Optional.empty());
        when(repository.save(any(TontineStock.class))).thenAnswer(call -> call.getArgument(0));
        TontineStockService service = new TontineStockService(repository, userService, movementService);

        StockTontineRequest request = new StockTontineRequest();
        request.setId(5L);
        request.setReference("TRQ-5");
        request.setCollector("com1");
        request.setDeliveryDate(LocalDate.of(2026, 12, 8));
        // 2 gros de 12 à 10 000 + 8 unités à 1 000 : 32 unités pour 28 000
        request.addItem(line(packItem(2, 12, 10_000d)));
        request.addItem(line(unitItem(8, 1_000d)));

        service.processStockDelivery(request);

        ArgumentCaptor<TontineStock> saved = ArgumentCaptor.forClass(TontineStock.class);
        verify(repository, times(1)).save(saved.capture());
        TontineStock stock = saved.getValue();
        assertEquals(32, stock.getAvailableQuantity());
        assertEquals(32, stock.getTotalQuantity());
        assertEquals(28_000d / 32d, stock.getWeightedAverageUnitPrice(), 0.0001);
        assertEquals(stock.getWeightedAverageUnitPrice(), stock.getUnitPrice(), 0.0001);
        verify(movementService, times(1)).record(
                any(), any(), any(), eq(5L), eq("TRQ-5"), any(), any(), any(), eq("com1"), anyLong(), any(),
                eq(TontineStockMovementType.STOCK_IN), eq(0), eq(32), eq(32));
    }

    @Test
    void secondDeliveryMixesWithExistingStockAtWeightedAverage() {
        TontineStock existing = new TontineStock();
        existing.setCommercial("com1");
        existing.setArticleId(1L);
        existing.setYear(2026);
        existing.setTotalQuantity(10);
        existing.setAvailableQuantity(10);
        existing.setDistributedQuantity(0);
        existing.setQuantityReturned(0);
        existing.setUnitPrice(800d);
        existing.setWeightedAverageUnitPrice(800d);
        when(repository.findByArticleIdAndCommercialAndYear(anyLong(), anyString(), anyInt())).thenReturn(Optional.of(existing));
        when(repository.save(any(TontineStock.class))).thenAnswer(call -> call.getArgument(0));
        TontineStockService service = new TontineStockService(repository, userService, movementService);

        StockTontineRequest request = new StockTontineRequest();
        request.setCollector("com1");
        request.setDeliveryDate(LocalDate.of(2026, 12, 8));
        request.addItem(line(unitItem(10, 1_200d)));

        service.processStockDelivery(request);

        assertEquals(20, existing.getAvailableQuantity());
        assertEquals(1_000d, existing.getWeightedAverageUnitPrice(), 0.0001);
        assertEquals(1_000d, existing.getUnitPrice(), 0.0001);
    }

    private static StockTontineRequestItem line(StockTontineRequestItem item) {
        Articles article = new Articles();
        article.setId(1L);
        article.setName("Riz");
        item.setArticle(article);
        return item;
    }

    private static StockTontineRequestItem packItem(int packs, int perPack, double packPrice) {
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setQuantity(packs * perPack);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.WHOLESALE);
        pricing.setPackCount(packs);
        pricing.setUnitsPerPack(perPack);
        pricing.setPackPrice(packPrice);
        pricing.setLineAmount(packs * packPrice);
        item.setSaleLine(pricing);
        item.setUnitPrice(TontineStockRequestSlices.effectiveUnitPrice(packs * packPrice, packs * perPack));
        return item;
    }

    private static StockTontineRequestItem unitItem(int quantity, double unitPrice) {
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        TontineStockRequestSlices.refreshUnitValuation(item);
        return item;
    }
}
