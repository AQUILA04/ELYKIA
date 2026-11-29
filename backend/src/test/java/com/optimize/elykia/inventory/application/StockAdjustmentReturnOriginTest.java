package com.optimize.elykia.inventory.application;

import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.StockAdjustment;
import com.optimize.elykia.inventory.domain.StockAdjustmentLine;
import com.optimize.elykia.inventory.domain.StockAdjustmentOrigin;
import com.optimize.elykia.inventory.domain.StockAdjustmentStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockAdjustmentRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReasonCodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StockAdjustmentReturnOriginTest {

    private StockAdjustmentRepository adjustmentRepository;
    private ArticlesRepository articlesRepository;
    private WarehouseStockService warehouseStockService;
    private StockAdjustmentService service;

    @BeforeEach
    void setUp() {
        adjustmentRepository = mock(StockAdjustmentRepository.class);
        articlesRepository = mock(ArticlesRepository.class);
        warehouseStockService = mock(WarehouseStockService.class);
        service = new StockAdjustmentService(adjustmentRepository, mock(StockReasonCodeRepository.class),
                articlesRepository, warehouseStockService);
        when(adjustmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(articlesRepository.findById(7L)).thenReturn(Optional.of(mock(Articles.class)));
    }

    private StockAdjustment submitted(StockAdjustmentOrigin origin) {
        StockAdjustment adj = new StockAdjustment();
        adj.setId(5L);
        adj.setReference("ADJ-5");
        adj.setAgencyId(1L);
        adj.setReasonCode("RETURN_SCRAP");
        adj.setOriginType(origin);
        adj.setCreatedBy("mag01");
        StockAdjustmentLine line = new StockAdjustmentLine();
        line.setArticleId(7L);
        line.setQuantityDelta(-3);
        line.setUnitCost(800.0);
        adj.addLine(line);
        adj.submit("mag01");
        when(adjustmentRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(adj));
        return adj;
    }

    @Test
    void approvingQuarantineScrap_onlyLeavesQuarantine() {
        submitted(StockAdjustmentOrigin.RETURN_QUARANTINE);

        StockAdjustment posted = service.approveAndPost(5L, "chef01");

        verify(warehouseStockService).scrapFromQuarantine(1L, 7L, 3);
        verify(warehouseStockService, never()).adjustPositionStock(any(), any(), anyInt(), any(), any(), any(), any(), any(), any(), any());
        assertEquals(StockAdjustmentStatus.POSTED, posted.getStatus());
    }

    @Test
    void approvingMissing_movesNoStock() {
        submitted(StockAdjustmentOrigin.RETURN_MISSING);

        service.approveAndPost(5L, "chef01");

        verifyNoInteractions(warehouseStockService);
    }

    @Test
    void rejectingQuarantineScrap_releasesGoodsToStock() {
        submitted(StockAdjustmentOrigin.RETURN_QUARANTINE);

        service.reject(5L, "Marchandise vendable", "chef01");

        verify(warehouseStockService).releaseFromQuarantine(eq(1L), any(), eq(3), eq(800.0), eq("STOCK_ADJUSTMENT"),
                eq(5L), eq("ADJ-5"), any(), eq("chef01"));
    }
}
