package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.*;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockRedesignDomainAndServiceTest {

    @Mock private WarehouseStockPositionRepository positionRepository;
    @Mock private WarehouseStockReservationRepository reservationRepository;
    @Mock private WarehouseStockLedgerEntryRepository ledgerRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private AgencyRepository agencyRepository;
    @Mock private FifoStockValuationService fifoStockValuationService;
    @Mock private StockPeriodRepository stockPeriodRepository;

    @Test
    void sortWhitelist_enforcesMaxPageSizeAndRejectsUnknownProperty() {
        SortWhitelist whitelist = SortWhitelist.of("articleId", "onHand");

        Pageable capped = whitelist.apply(PageRequest.of(0, 500, Sort.by("onHand").descending()));
        assertEquals(100, capped.getPageSize());
        assertEquals(Sort.Direction.DESC, capped.getSort().getOrderFor("onHand").getDirection());

        assertThrows(CustomValidationException.class,
                () -> whitelist.apply(PageRequest.of(0, 20, Sort.by("secretInternalField"))));
    }

    @Test
    void pageResponse_matchesViaDtoShape() {
        PageResponse<String> resp = PageResponse.of(new PageImpl<>(List.of("A", "B"), PageRequest.of(1, 20), 42));
        assertEquals(2, resp.content().size());
        assertEquals(20, resp.page().size());
        assertEquals(1, resp.page().number());
        assertEquals(42L, resp.page().totalElements());
        assertEquals(3, resp.page().totalPages());
    }

    @Test
    void warehouseStockService_blocksReleaseOnFrozenPositionAndNeverWritesArticlesCounter() {
        WarehouseStockService service = new WarehouseStockService(
                positionRepository, reservationRepository, ledgerRepository,
                articlesRepository, agencyRepository, fifoStockValuationService);
        service.setStockPeriodRepository(stockPeriodRepository);

        Articles article = new Articles();
        article.setId(10L);
        article.setName("Riz 25kg");
        article.setStockQuantity(99); // compteur legacy figé

        WarehouseStockPosition frozenPos = WarehouseStockPosition.open(1L, 10L);
        frozenPos.setOnHandQuantity(50);
        frozenPos.setFrozenByCountId(77L);
        frozenPos.recomputeStockState();

        assertEquals(StockState.FROZEN, frozenPos.getStockState());
        when(positionRepository.findForUpdate(1L, 10L)).thenReturn(Optional.of(frozenPos));

        CustomValidationException ex = assertThrows(CustomValidationException.class, () ->
                service.recordStockRelease(1L, article, 5, 0, 1000.0, "SORTIE",
                        "STOCK_REQUEST", 1L, "REQ-1", "COM001", "Test", "storekeeper"));
        assertTrue(ex.getMessage().contains("gelé"));
        assertEquals(99, article.getStockQuantity());
    }

    @Test
    void warehouseStockService_blocksMovementWhenPeriodClosed() {
        WarehouseStockService service = new WarehouseStockService(
                positionRepository, reservationRepository, ledgerRepository,
                articlesRepository, agencyRepository, fifoStockValuationService);
        service.setStockPeriodRepository(stockPeriodRepository);

        Articles article = new Articles();
        article.setId(10L);
        article.setName("Huile 5L");

        when(stockPeriodRepository.existsByAgencyIdAndPeriodYearAndPeriodMonthAndStatus(
                eq(1L), anyInt(), anyInt(), eq(StockPeriodStatus.CLOSED))).thenReturn(true);

        CustomValidationException ex = assertThrows(CustomValidationException.class, () ->
                service.recordStockEntry(1L, article, 10, 5000.0, "ENTREE",
                        "STOCK_RECEPTION", 1L, "REC-1", "storekeeper", "Test", "storekeeper"));
        assertTrue(ex.getMessage().contains("clôturée"));
    }

    @Test
    void purchaseOrder_enforcesLifecycleAndRoleSeparation() {
        PurchaseOrder po = new PurchaseOrder();
        po.setReference("BC-2026-0001");
        po.setAgencyId(1L);
        PurchaseOrderLine line = new PurchaseOrderLine();
        line.setArticleId(10L);
        line.setQuantityOrdered(20);
        line.setUnitPrice(1000.0);
        line.setTotalPrice(20000.0);
        po.addLine(line);

        po.submit("cm.user");
        assertEquals(PurchaseOrderStatus.SUBMITTED, po.getStatus());
        assertThrows(CustomValidationException.class, () -> po.approve("cm.user"));

        po.approve("ges.user");
        assertEquals(PurchaseOrderStatus.APPROVED, po.getStatus());

        po.send("cm.user");
        assertEquals(PurchaseOrderStatus.SENT, po.getStatus());

        line.setQuantityReceived(10);
        po.refreshReceptionStatus();
        assertEquals(PurchaseOrderStatus.PARTIALLY_RECEIVED, po.getStatus());

        line.setQuantityReceived(20);
        po.refreshReceptionStatus();
        assertEquals(PurchaseOrderStatus.RECEIVED, po.getStatus());

        po.close("cm.user");
        assertEquals(PurchaseOrderStatus.CLOSED, po.getStatus());
    }

    @Test
    void stockAdjustment_enforcesRoleSeparation() {
        StockAdjustment adj = new StockAdjustment();
        adj.setReference("ADJ-2026-0001");
        adj.setAgencyId(1L);
        adj.setReasonCode("BREAKAGE");
        adj.setCreatedBy("mag.user");
        StockAdjustmentLine line = new StockAdjustmentLine();
        line.setArticleId(10L);
        line.setQuantityDelta(-2);
        line.setUnitCost(5000.0);
        line.setTotalCost(10000.0);
        adj.addLine(line);

        adj.submit("mag.user");
        assertEquals(StockAdjustmentStatus.SUBMITTED, adj.getStatus());
        assertThrows(CustomValidationException.class, () -> adj.approve("mag.user"));

        adj.approve("cm.user");
        assertEquals(StockAdjustmentStatus.APPROVED, adj.getStatus());

        adj.markPosted("cm.user");
        assertEquals(StockAdjustmentStatus.POSTED, adj.getStatus());
    }

    @Test
    void stockCountLine_computesDiscrepancyAndToleranceThresholds() {
        StockCountLine line = new StockCountLine();
        line.setSystemQuantity(100);
        line.setUnitCost(2000.0);
        line.recordCount(1, 95, "mag1", "Écart constaté");

        assertEquals(-5, line.getDiscrepancyQuantity());
        assertEquals(-10000.0, line.getDiscrepancyValue());
        assertTrue(line.exceedsTolerance(1, 2.0, 5000.0));

        line.recordCount(2, 99, "mag2", "Recompté");
        assertEquals(-1, line.getDiscrepancyQuantity());
        assertEquals(-2000.0, line.getDiscrepancyValue());
        assertFalse(line.exceedsTolerance(1, 2.0, 5000.0));
    }

    @Test
    void stockPeriod_requiresReasonToReopen() {
        StockPeriod period = new StockPeriod();
        period.setAgencyId(1L);
        period.setPeriodYear(2026);
        period.setPeriodMonth(11);

        period.startClosing("cm.user");
        assertEquals(StockPeriodStatus.CLOSING, period.getStatus());

        period.close("ges.user", 1_500_000.0, 42);
        assertEquals(StockPeriodStatus.CLOSED, period.getStatus());
        assertEquals(1_500_000.0, period.getTotalValuation());

        assertThrows(CustomValidationException.class, () -> period.reopen("admin", ""));
        period.reopen("admin", "Correction réception tardive");
        assertEquals(StockPeriodStatus.OPEN, period.getStatus());
    }
}
