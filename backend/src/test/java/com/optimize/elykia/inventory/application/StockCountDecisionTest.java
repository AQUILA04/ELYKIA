package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.domain.StockCount;
import com.optimize.elykia.inventory.domain.StockCountDecision;
import com.optimize.elykia.inventory.domain.StockCountLine;
import com.optimize.elykia.inventory.domain.StockCountLineStatus;
import com.optimize.elykia.inventory.domain.StockCountStatus;
import com.optimize.elykia.inventory.domain.StockSettings;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockCountLineRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockCountRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockPositionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Revue des écarts d'inventaire : aucune campagne ne passe en stock tant qu'un écart hors tolérance
 * n'a pas de décision motivée, ni tant qu'une ligne reste à recompter.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockCountDecisionTest {

    @Mock private StockCountRepository countRepository;
    @Mock private StockCountLineRepository lineRepository;
    @Mock private WarehouseStockPositionRepository positionRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private WarehouseStockService warehouseStockService;
    @Mock private StockV2QueryService stockV2QueryService;
    @Mock private StockAdjustmentService stockAdjustmentService;

    @InjectMocks
    private StockCountService service;

    private StockCount count;

    @BeforeEach
    void setUp() {
        count = new StockCount();
        count.setId(1L);
        count.setAgencyId(1L);
        count.setStatus(StockCountStatus.REVIEW);
        when(countRepository.findById(1L)).thenReturn(Optional.of(count));
        when(countRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(count));
        when(stockV2QueryService.getSettings(1L)).thenReturn(new StockSettings());
        when(lineRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private StockCountLine lineWithGap(Long id, int system, int counted) {
        StockCountLine line = new StockCountLine();
        line.setId(id);
        line.setSystemQuantity(system);
        line.setUnitCost(2000.0);
        line.recordCount(1, counted, "mag1", null);
        when(lineRepository.findByIdAndStockCountId(id, 1L)).thenReturn(Optional.of(line));
        return line;
    }

    @Test
    void decideLine_requiresAReasonAndAnImputeeForImputation() {
        lineWithGap(10L, 100, 95);

        assertThrows(CustomValidationException.class,
                () -> service.decideLine(1L, 10L, StockCountDecision.ACCEPT, "  ", null));
        assertThrows(CustomValidationException.class,
                () -> service.decideLine(1L, 10L, StockCountDecision.IMPUTE_STOREKEEPER, "Casse non déclarée", null));

        StockCountLine decided = service.decideLine(1L, 10L, StockCountDecision.ACCEPT, "Perte constatée", null);
        assertEquals(StockCountLineStatus.DECIDED, decided.getStatus());
    }

    @Test
    void submit_refusesWhileAnOutOfToleranceGapIsUndecided() {
        StockCountLine line = lineWithGap(10L, 100, 95);
        when(lineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(1L)).thenReturn(List.of(line));

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.submit(1L, "chefmag"));
        assertTrue(ex.getMessage().contains("attendent une décision"));
        verify(countRepository, never()).save(any());
    }

    @Test
    void submit_refusesWhileALineMustBeRecounted() {
        StockCountLine line = lineWithGap(10L, 100, 95);
        service.decideLine(1L, 10L, StockCountDecision.RECOUNT, "Doute sur le rayon", null);
        when(lineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(1L)).thenReturn(List.of(line));

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.submit(1L, "chefmag"));
        assertTrue(ex.getMessage().contains("recompter"));
    }

    @Test
    void submit_passesOnceEveryGapIsDecided() {
        StockCountLine line = lineWithGap(10L, 100, 95);
        service.decideLine(1L, 10L, StockCountDecision.IMPUTE_STOREKEEPER, "Manquant après contrôle", "mag1");
        when(lineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(1L)).thenReturn(List.of(line));
        when(countRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertDoesNotThrow(() -> service.submit(1L, "chefmag"));
        verify(countRepository).save(count);
    }
}
