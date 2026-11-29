package com.optimize.elykia.commercialstock.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus;
import com.optimize.elykia.commercialstock.api.LegacyStockReturnGateway;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.domain.CommercialStockReturn;
import com.optimize.elykia.commercialstock.domain.CommercialStockReturnItem;
import com.optimize.elykia.commercialstock.infrastructure.persistence.CommercialStockReturnRepository;
import com.optimize.elykia.inventory.application.StockAdjustmentService;
import com.optimize.elykia.inventory.application.WarehouseStockService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.StockAdjustment;
import com.optimize.elykia.inventory.domain.StockAdjustmentOrigin;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockAdjustmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CommercialStockReturnControlServiceTest {

    @Mock private CommercialStockReturnRepository returnRepository;
    @Mock private CommercialStockRequestService requestService;
    @Mock private ObjectProvider<LegacyStockReturnGateway> gateways;
    @Mock private LegacyStockReturnGateway creditGateway;
    @Mock private WarehouseStockService warehouseStockService;
    @Mock private StockAdjustmentService adjustmentService;
    @Mock private StockAdjustmentRepository adjustmentRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private UserService userService;

    private CommercialStockReturnControlService service;
    private CommercialStockReturn ret;

    @BeforeEach
    void setUp() {
        service = new CommercialStockReturnControlService(returnRepository, requestService, gateways,
                warehouseStockService, adjustmentService, adjustmentRepository, articlesRepository, userService);
        User user = mock(User.class);
        when(user.getUsername()).thenReturn("mag01");
        when(userService.getCurrentUser()).thenReturn(user);
        when(creditGateway.activityType()).thenReturn(StockActivityType.CREDIT);
        when(gateways.orderedStream()).thenAnswer(inv -> Stream.of(creditGateway));
        when(returnRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        Articles article = mock(Articles.class);
        when(article.getId()).thenReturn(7L);
        when(article.getPurchasePrice()).thenReturn(1000.0);
        when(articlesRepository.findById(7L)).thenReturn(Optional.of(article));
        when(adjustmentService.createAdjustment(any(), any(), any(), any(), any(), any(), any())).thenAnswer(inv -> {
            StockAdjustment a = new StockAdjustment();
            a.setId(inv.getArgument(2) == StockAdjustmentOrigin.RETURN_QUARANTINE ? 50L : 60L);
            return a;
        });
        when(adjustmentService.submit(any(), any())).thenAnswer(inv -> {
            StockAdjustment a = new StockAdjustment();
            a.setId(inv.getArgument(0));
            return a;
        });

        ret = new CommercialStockReturn();
        ret.setId(4L);
        ret.setReference("RET-4");
        ret.setAgencyId(1L);
        ret.setCommercialUsername("com01");
        ret.setActivityType(StockActivityType.CREDIT);
        ret.setLegacyCreditReturnId(40L);
        ret.setStatus(CommercialStockReturnStatus.CREATED);
        CommercialStockReturnItem item = new CommercialStockReturnItem();
        item.setId(11L);
        item.setArticleId(7L);
        item.setItemName("SUCRE");
        item.setQuantity(10);
        item.setUnitPurchaseCost(800.0);
        ret.addItem(item);
        when(returnRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(ret));
    }

    private CommercialStockReturnControlService.InspectLine line(int good, int damaged, int expired, int missing) {
        return new CommercialStockReturnControlService.InspectLine(11L, good, damaged, expired, missing, null);
    }

    @Test
    void inspect_refusesBreakdownThatDoesNotMatchDeclared() {
        assertThrows(CustomValidationException.class, () -> service.inspect(4L, List.of(line(6, 1, 1, 1))));
        assertEquals(CommercialStockReturnStatus.CREATED, ret.getStatus());
    }

    @Test
    void inspect_defaultsUnlistedLinesToGood() {
        var detail = service.inspect(4L, List.of());

        assertEquals(CommercialStockReturnStatus.INSPECTED, ret.getStatus());
        assertEquals(10, detail.lines().get(0).quantityGood());
        assertEquals("mag01", ret.getInspectedBy());
        assertEquals("TO_VALIDATE", detail.header().stage());
    }

    @Test
    void validate_requiresInspection() {
        assertThrows(CustomValidationException.class, () -> service.validate(4L));
        verifyNoInteractions(creditGateway);
    }

    @Test
    @SuppressWarnings("unchecked")
    void validate_legacyReturn_entersAllButMissing_quarantinesUnusable_andSubmitsAdjustments() {
        service.inspect(4L, List.of(line(6, 2, 1, 1)));

        service.validate(4L);

        ArgumentCaptor<Map<Long, Integer>> toWarehouse = ArgumentCaptor.forClass(Map.class);
        verify(creditGateway).validate(eq(40L), toWarehouse.capture());
        assertEquals(9, toWarehouse.getValue().get(7L));
        verify(requestService, never()).validateUnifiedReturn(any(), any());
        verify(warehouseStockService).moveToQuarantine(eq(1L), any(), eq(3), eq(800.0), any(), eq(4L), eq("RET-4"), any(), eq("mag01"));

        ArgumentCaptor<List<Map<String, Object>>> scrapLines = ArgumentCaptor.forClass(List.class);
        verify(adjustmentService).createAdjustment(eq(1L), eq("RETURN_SCRAP"), eq(StockAdjustmentOrigin.RETURN_QUARANTINE),
                eq(4L), any(), scrapLines.capture(), eq("mag01"));
        assertEquals(-3, scrapLines.getValue().get(0).get("quantityDelta"));

        ArgumentCaptor<List<Map<String, Object>>> missingLines = ArgumentCaptor.forClass(List.class);
        verify(adjustmentService).createAdjustment(eq(1L), eq("LOSS"), eq(StockAdjustmentOrigin.RETURN_MISSING),
                eq(4L), any(), missingLines.capture(), eq("mag01"));
        assertEquals(-1, missingLines.getValue().get(0).get("quantityDelta"));
        assertEquals("com01", missingLines.getValue().get(0).get("imputeUsername"));

        assertEquals(CommercialStockReturnStatus.VALIDATED, ret.getStatus());
        assertEquals(50L, ret.getScrapAdjustmentId());
        assertEquals(60L, ret.getMissingAdjustmentId());
    }

    @Test
    void validate_cleanUnifiedReturn_usesEngineWithoutAdjustment() {
        ret.setLegacyCreditReturnId(null);
        service.inspect(4L, List.of(line(10, 0, 0, 0)));

        service.validate(4L);

        verify(requestService).validateUnifiedReturn(ret, Map.of(7L, 10));
        verifyNoInteractions(adjustmentService);
        verify(warehouseStockService, never()).moveToQuarantine(any(), any(), anyInt(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void refuse_requiresReasonAndGoesThroughLegacyFlow() {
        assertThrows(CustomValidationException.class, () -> service.refuse(4L, " "));

        service.refuse(4L, "Marchandise non conforme");

        verify(creditGateway).refuse(40L);
        assertEquals(CommercialStockReturnStatus.REFUSED, ret.getStatus());
        assertEquals("Marchandise non conforme", ret.getRefusalReason());
    }

    @Test
    void stats_computesGoodRate() {
        when(returnRepository.returnStats(eq("com01"), any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{3L, 40L, 30L, 5L, 3L, 2L}));

        var stats = service.stats("com01", null);

        assertEquals(90, stats.days());
        assertEquals(75.0, stats.goodRate());
        assertEquals(2, stats.missing());
    }

    @Test
    void stages_mapStatuses() {
        assertEquals("TO_INSPECT", CommercialStockReturnControlService.stageOf(CommercialStockReturnStatus.CREATED));
        assertEquals("VALIDATED", CommercialStockReturnControlService.stageOf(CommercialStockReturnStatus.RECEIVED));
        assertThrows(CustomValidationException.class, () -> CommercialStockReturnControlService.statusesFor("FOO"));
    }
}
