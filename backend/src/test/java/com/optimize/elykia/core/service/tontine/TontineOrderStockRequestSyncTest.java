package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.core.dto.StockRequestOrderImpactDto;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.SaleLinePricing;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.entity.stock.StockTontineRequestDeliveryLink;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItemSource;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.enumaration.SalePackMode;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.repository.StockTontineRequestItemSourceRepository;
import com.optimize.elykia.core.service.stock.StockTontineRequestService;
import com.optimize.elykia.core.util.TontineStockRequestSlices;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TontineOrderStockRequestSyncTest {

    @Mock
    private StockTontineRequestDeliveryLinkRepository linkRepository;
    @Mock
    private StockTontineRequestItemSourceRepository sourceRepository;
    @Mock
    private StockTontineRequestService stockTontineRequestService;
    @Mock
    private EntityManager entityManager;

    private TontineOrderStockRequestSync sync;

    @BeforeEach
    void setUp() {
        sync = new TontineOrderStockRequestSync(linkRepository, sourceRepository, stockTontineRequestService, entityManager);
        when(sourceRepository.findByDeliveryId(any())).thenReturn(List.of());
    }

    @Test
    void requestHoldingOnlyThisOrderIsCancelled() {
        TontineDelivery order = delivery(7L, packItem(article(1L), 1, 12, 10_000d));
        StockTontineRequest request = request(1L, StockRequestStatus.VALIDATED, order);
        StockTontineRequestDeliveryLink mine = link(request, order);
        when(linkRepository.findByDeliveryId(7L)).thenReturn(List.of(mine));
        when(linkRepository.findByStockRequestId(1L)).thenReturn(List.of(mine));

        StockRequestOrderImpactDto.Summary summary = sync.detach(order);

        verify(stockTontineRequestService).cancelBecauseOrderChanged(request);
        assertEquals(StockRequestOrderImpactDto.CANCEL, summary.getRequests().get(0).getAction());
        assertTrue(summary.getMessage().contains("TRQ-1"));
        assertTrue(summary.getMessage().contains("annulée"));
        request.getItems().forEach(item -> assertTrue(item.getSources().isEmpty()));
        verify(entityManager).flush();
    }

    @Test
    void groupedRequestOnlyLosesThisOrder() {
        TontineDelivery order = delivery(7L, packItem(article(1L), 1, 12, 10_000d));
        TontineDelivery other = delivery(8L, packItem(article(1L), 2, 12, 10_000d));
        StockTontineRequest request = request(1L, StockRequestStatus.CREATED, order, other);
        StockTontineRequestDeliveryLink mine = link(request, order);
        StockTontineRequestDeliveryLink theirs = link(request, other);
        when(linkRepository.findByDeliveryId(7L)).thenReturn(List.of(mine));
        when(linkRepository.findByStockRequestId(1L)).thenReturn(List.of(mine, theirs));

        StockRequestOrderImpactDto.Summary summary = sync.detach(order);

        verify(stockTontineRequestService, never()).cancelBecauseOrderChanged(any());
        verify(stockTontineRequestService).update(request);
        verify(linkRepository).delete(mine);
        verify(linkRepository, never()).delete(theirs);
        assertEquals(StockRequestOrderImpactDto.REMOVE_ORDER, summary.getRequests().get(0).getAction());
        StockTontineRequestItem line = request.getItems().iterator().next();
        assertEquals(24, line.getQuantity());
        assertEquals(20_000d, line.getSaleLine().getLineAmount());
        assertEquals(20_000d, request.getTotalSalePrice());
        assertEquals(StockRequestStatus.CREATED, request.getStatus());
    }

    @Test
    void deliveredRequestStaysAsItIs() {
        TontineDelivery order = delivery(7L, packItem(article(1L), 1, 12, 10_000d));
        StockTontineRequest request = request(1L, StockRequestStatus.DELIVERED, order);
        StockTontineRequestDeliveryLink mine = link(request, order);
        when(linkRepository.findByDeliveryId(7L)).thenReturn(List.of(mine));
        when(linkRepository.findByStockRequestId(1L)).thenReturn(List.of(mine));

        StockRequestOrderImpactDto.Summary summary = sync.detach(order);

        verify(stockTontineRequestService, never()).cancelBecauseOrderChanged(any());
        verify(stockTontineRequestService, never()).update(any());
        assertEquals(StockRequestOrderImpactDto.UNCHANGED, summary.getRequests().get(0).getAction());
        assertEquals(StockRequestStatus.DELIVERED, request.getStatus());
        request.getItems().forEach(item -> assertTrue(item.getSources().isEmpty()));
    }

    @Test
    void cancellingKeepsDeliveredRequestIntactAndOnlyDropsTheLink() {
        TontineDelivery order = delivery(7L, packItem(article(1L), 1, 12, 10_000d));
        StockTontineRequest request = request(1L, StockRequestStatus.DELIVERED, order);
        StockTontineRequestItem line = request.getItems().iterator().next();
        assertFalse(line.getSources().isEmpty());
        List<StockTontineRequestItemSource> sources = new java.util.ArrayList<>(line.getSources());
        int sourceCount = sources.size();
        int quantity = line.getQuantity();
        double total = request.getTotalSalePrice();
        StockTontineRequestDeliveryLink mine = link(request, order);
        when(linkRepository.findByDeliveryId(7L)).thenReturn(List.of(mine));
        when(linkRepository.findByStockRequestId(1L)).thenReturn(List.of(mine));
        when(sourceRepository.findByDeliveryId(7L)).thenReturn(sources);

        StockRequestOrderImpactDto.Summary summary = sync.detachForCancellation(order);

        assertEquals(State.DELETED, mine.getState());
        verify(linkRepository).save(mine);
        verify(stockTontineRequestService, never()).cancelBecauseOrderChanged(any());
        verify(stockTontineRequestService, never()).update(any());
        assertEquals(StockRequestOrderImpactDto.UNCHANGED, summary.getRequests().get(0).getAction());
        assertEquals(StockRequestStatus.DELIVERED, request.getStatus());
        assertEquals(quantity, line.getQuantity());
        assertEquals(total, request.getTotalSalePrice());
        assertEquals(sourceCount, line.getSources().size());
    }

    @Test
    void cancellingAnOpenRequestStillCancelsIt() {
        TontineDelivery order = delivery(7L, packItem(article(1L), 1, 12, 10_000d));
        StockTontineRequest request = request(1L, StockRequestStatus.VALIDATED, order);
        StockTontineRequestDeliveryLink mine = link(request, order);
        when(linkRepository.findByDeliveryId(7L)).thenReturn(List.of(mine));
        when(linkRepository.findByStockRequestId(1L)).thenReturn(List.of(mine));

        StockRequestOrderImpactDto.Summary summary = sync.detachForCancellation(order);

        verify(stockTontineRequestService).cancelBecauseOrderChanged(request);
        assertEquals(StockRequestOrderImpactDto.CANCEL, summary.getRequests().get(0).getAction());
    }

    @Test
    void legacyGroupedRequestLosesUnitsOfThisOrder() {
        TontineDelivery order = delivery(7L, unitItem(article(1L), 4, 1_000d));
        TontineDelivery other = delivery(8L, unitItem(article(1L), 6, 1_000d));
        StockTontineRequest request = new StockTontineRequest();
        request.setId(1L);
        request.setReference("TRQ-1");
        request.setStatus(StockRequestStatus.VALIDATED);
        StockTontineRequestItem legacy = new StockTontineRequestItem();
        legacy.setArticle(article(1L));
        legacy.setQuantity(10);
        legacy.setUnitPrice(1_000d);
        legacy.setPurchasePrice(600d);
        TontineStockRequestSlices.refreshUnitValuation(legacy);
        request.addItem(legacy);
        StockTontineRequestDeliveryLink mine = link(request, order);
        StockTontineRequestDeliveryLink theirs = link(request, other);
        when(linkRepository.findByDeliveryId(7L)).thenReturn(List.of(mine));
        when(linkRepository.findByStockRequestId(1L)).thenReturn(List.of(mine, theirs));
        when(stockTontineRequestService.getById(1L)).thenReturn(request);

        sync.detach(order);

        assertEquals(6, legacy.getQuantity());
        assertEquals(6_000d, request.getTotalSalePrice());
        assertEquals(3_600d, request.getTotalPurchasePrice());
    }

    @Test
    void previewChangesNothing() {
        TontineDelivery order = delivery(7L, packItem(article(1L), 1, 12, 10_000d));
        StockTontineRequest request = request(1L, StockRequestStatus.VALIDATED, order);
        StockTontineRequestDeliveryLink mine = link(request, order);
        when(linkRepository.findByDeliveryId(7L)).thenReturn(List.of(mine));
        when(linkRepository.findByStockRequestId(1L)).thenReturn(List.of(mine));

        StockRequestOrderImpactDto.Summary summary = sync.preview(7L);

        assertEquals(StockRequestOrderImpactDto.CANCEL, summary.getRequests().get(0).getAction());
        verify(stockTontineRequestService, never()).cancelBecauseOrderChanged(any());
        assertEquals(StockRequestStatus.VALIDATED, request.getStatus());
    }

    @Test
    void noLinkMeansNoMessage() {
        when(linkRepository.findByDeliveryId(9L)).thenReturn(List.of());

        assertEquals("", sync.preview(9L).getMessage());
    }

    private StockTontineRequest request(Long id, StockRequestStatus status, TontineDelivery... orders) {
        StockTontineRequest request = new StockTontineRequest();
        request.setId(id);
        request.setReference("TRQ-" + id);
        request.setStatus(status);
        TontineStockRequestSlices.aggregate(List.of(orders)).forEach(draft -> {
            StockTontineRequestItem item = TontineStockRequestSlices.toItem(draft);
            item.setPurchasePrice(500d);
            request.addItem(item);
        });
        request.setTotalSalePrice(request.getItems().stream().mapToDouble(TontineStockRequestSlices::saleAmount).sum());
        when(stockTontineRequestService.getById(id)).thenReturn(request);
        return request;
    }

    private StockTontineRequestDeliveryLink link(StockTontineRequest request, TontineDelivery order) {
        StockTontineRequestDeliveryLink link = new StockTontineRequestDeliveryLink();
        link.setStockTontineRequest(request);
        link.setDelivery(order);
        return link;
    }

    private static Articles article(long id) {
        Articles article = new Articles();
        article.setId(id);
        article.setName("Riz");
        return article;
    }

    private static TontineDelivery delivery(long id, TontineDeliveryItem item) {
        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(id);
        delivery.addItem(item);
        return delivery;
    }

    private static TontineDeliveryItem packItem(Articles article, int packs, int perPack, double packPrice) {
        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticles(article);
        item.setQuantity(packs * perPack);
        item.setUnitPrice(packPrice);
        item.setTotalPrice(packs * packPrice);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.WHOLESALE);
        pricing.setPackLabel("Gros");
        pricing.setPackCount(packs);
        pricing.setUnitsPerPack(perPack);
        pricing.setPackPrice(packPrice);
        pricing.setLineAmount(packs * packPrice);
        item.setSaleLine(pricing);
        return item;
    }

    private static TontineDeliveryItem unitItem(Articles article, int quantity, double unitPrice) {
        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticles(article);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        item.setTotalPrice(quantity * unitPrice);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.UNIT);
        pricing.setPackLabel("Unité");
        pricing.setPackPrice(unitPrice);
        pricing.setLineAmount(quantity * unitPrice);
        item.setSaleLine(pricing);
        return item;
    }
}
