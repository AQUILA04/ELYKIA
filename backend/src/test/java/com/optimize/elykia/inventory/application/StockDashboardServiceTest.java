package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.domain.StockPeriodStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleStockLotRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.PurchaseOrderRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockAdjustmentRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockCountRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockPeriodRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockLedgerEntryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockTransferRepository;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StockDashboardServiceTest {

    private StockV2QueryService queryService;
    private ArticleStockLotRepository lotRepository;
    private WarehouseStockLedgerEntryRepository ledgerRepository;
    private PurchaseOrderRepository purchaseOrderRepository;
    private StockReceptionRepository receptionRepository;
    private WarehouseStockTransferRepository transferRepository;
    private StockAdjustmentRepository adjustmentRepository;
    private StockPeriodRepository periodRepository;
    private AgencyRepository agencyRepository;
    private StockDashboardService service;

    @BeforeEach
    void setUp() {
        queryService = mock(StockV2QueryService.class);
        lotRepository = mock(ArticleStockLotRepository.class);
        ledgerRepository = mock(WarehouseStockLedgerEntryRepository.class);
        purchaseOrderRepository = mock(PurchaseOrderRepository.class);
        receptionRepository = mock(StockReceptionRepository.class);
        transferRepository = mock(WarehouseStockTransferRepository.class);
        adjustmentRepository = mock(StockAdjustmentRepository.class);
        periodRepository = mock(StockPeriodRepository.class);
        agencyRepository = mock(AgencyRepository.class);
        service = new StockDashboardService(queryService, lotRepository, ledgerRepository,
                purchaseOrderRepository, receptionRepository, transferRepository, mock(StockCountRepository.class),
                adjustmentRepository, periodRepository, agencyRepository);

        when(queryService.summarizePositionsInScope(any(), any(), any(), any())).thenReturn(new StockV2QueryService.PositionsSummaryDto(
                Map.of(), 10, 100, 20, 80, 5, 3, 2, 4, 1));
        when(queryService.summarizeLedgerInScope(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new StockV2QueryService.LedgerSummaryDto(40, 30, 12, 400_000.0, 300_000.0));
        when(lotRepository.openValuationByAgency()).thenReturn(List.of(new Object[]{1L, 5_000_000.0}, new Object[]{2L, 1_000_000.0}));
        when(transferRepository.inTransitTotals(any())).thenReturn(List.<Object[]>of(new Object[]{2L, 12L, 90_000.0}));
        when(adjustmentRepository.submittedTotals(any())).thenReturn(List.<Object[]>of(new Object[]{4L, 58_200.0}));
        when(receptionRepository.countByStatus(any())).thenReturn(List.<Object[]>of(new Object[]{"DRAFT", 3L, 1L}));
        when(purchaseOrderRepository.findAwaiting(any(), any(), any())).thenReturn(List.of());
        when(ledgerRepository.monthlyFlows(any(), any())).thenReturn(List.of());
        Agency lome = mock(Agency.class);
        when(lome.getId()).thenReturn(1L);
        when(lome.getName()).thenReturn("Lomé Centre");
        Agency kara = mock(Agency.class);
        when(kara.getId()).thenReturn(2L);
        when(kara.getName()).thenReturn("Kara");
        when(agencyRepository.findAllByActiveTrue()).thenReturn(List.of(kara, lome));
        when(agencyRepository.findById(1L)).thenReturn(Optional.of(lome));
        when(periodRepository.existsByAgencyIdAndPeriodYearAndPeriodMonthAndStatus(eq(1L), anyInt(), anyInt(), eq(StockPeriodStatus.CLOSED)))
                .thenReturn(true);
    }

    @Test
    void allAgencies_sumsValuesAndComparesAgencies() {
        StockDashboardService.Dashboard d = service.dashboard(null, "MONTH");

        assertEquals(6_000_000.0, d.location().warehouseValue());
        assertEquals(1, d.attention().receptionsToValidate());
        assertEquals(4, d.attention().adjustmentsToApprove());
        assertEquals(2, d.attention().transfersInTransit());
        assertFalse(d.attention().previousMonthClosed(), "Kara n'a pas clôturé");
        assertEquals(List.of("Lomé Centre", "Kara"), d.agencies().stream().map(StockDashboardService.AgencyRow::agencyName).toList());
        assertFalse(d.agencies().get(1).previousMonthClosed());
        assertEquals(6, d.months().size());
    }

    @Test
    void oneAgency_hasNoComparison() {
        StockDashboardService.Dashboard d = service.dashboard(1L, "WEEK");

        assertEquals("Lomé Centre", d.agencyName());
        assertEquals(5_000_000.0, d.location().warehouseValue());
        assertTrue(d.attention().previousMonthClosed());
        assertTrue(d.agencies().isEmpty());
        assertEquals("WEEK", d.periodFlow().period());
    }

    @Test
    void months_fillGapsAndUseAbsoluteReleases() {
        LocalDate today = LocalDate.of(2026, 11, 29);
        when(ledgerRepository.monthlyFlows(any(), eq(LocalDate.of(2026, 6, 1))))
                .thenReturn(List.<Object[]>of(new Object[]{2026, 10, 500.0, -300.0}));

        List<StockDashboardService.MonthFlow> months = service.months(null, today);

        assertEquals("2026-06", months.get(0).month());
        assertEquals("2026-11", months.get(5).month());
        assertEquals(500.0, months.get(4).entries());
        assertEquals(300.0, months.get(4).releases());
        assertEquals(0.0, months.get(5).entries());
    }

    @Test
    void unknownPeriod_isRefused() {
        assertThrows(CustomValidationException.class, () -> service.periodFlow(null, "DECADE", LocalDate.now()));
    }
}
