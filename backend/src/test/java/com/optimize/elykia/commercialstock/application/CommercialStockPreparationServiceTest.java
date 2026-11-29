package com.optimize.elykia.commercialstock.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus;
import com.optimize.elykia.commercialstock.api.LegacyStockRequestGateway;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.domain.CommercialStockRequest;
import com.optimize.elykia.commercialstock.domain.CommercialStockRequestItem;
import com.optimize.elykia.commercialstock.infrastructure.persistence.CommercialStockRequestRepository;
import com.optimize.elykia.inventory.application.StockCountService;
import com.optimize.elykia.inventory.domain.StockCountType;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleStockLotRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockPositionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockReservationRepository;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CommercialStockPreparationServiceTest {

    @Mock private CommercialStockRequestRepository requestRepository;
    @Mock private CommercialStockRequestFacade facade;
    @Mock private ObjectProvider<LegacyStockRequestGateway> gateways;
    @Mock private LegacyStockRequestGateway creditGateway;
    @Mock private WarehouseStockReservationRepository reservationRepository;
    @Mock private WarehouseStockPositionRepository positionRepository;
    @Mock private ArticleStockLotRepository lotRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private AgencyRepository agencyRepository;
    @Mock private StockCountService stockCountService;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private UserService userService;

    private CommercialStockPreparationService service;
    private CommercialStockRequest request;

    @BeforeEach
    void setUp() {
        service = new CommercialStockPreparationService(requestRepository, facade, gateways, reservationRepository,
                positionRepository, lotRepository, articlesRepository, agencyRepository, stockCountService,
                transactionManager, userService);
        User user = mock(User.class);
        when(user.getUsername()).thenReturn("mag01");
        when(userService.getCurrentUser()).thenReturn(user);
        when(creditGateway.activityType()).thenReturn(StockActivityType.CREDIT);
        when(gateways.orderedStream()).thenAnswer(inv -> Stream.of(creditGateway));
        when(articlesRepository.findAllById(any())).thenReturn(List.of());
        when(positionRepository.findByAgencyIdAndArticleIdIn(any(), any())).thenReturn(List.of());
        when(lotRepository.findOpenLotsForArticleAndAgencyStrictOrderByFifo(any(), any(), any())).thenReturn(List.of());
        when(reservationRepository.findByReservationTypeAndReferenceId(any(), any())).thenReturn(List.of());

        request = new CommercialStockRequest();
        request.setId(3L);
        request.setReference("REQ-3");
        request.setAgencyId(1L);
        request.setCommercialUsername("com01");
        request.setActivityType(StockActivityType.CREDIT);
        request.setStatus(CommercialStockRequestStatus.VALIDATED);
        request.addItem(item(10L, 7L, 5, 5));
        request.addItem(item(11L, 8L, 4, 2));
        when(requestRepository.findByIdWithItems(3L)).thenReturn(Optional.of(request));
        when(requestRepository.findById(3L)).thenReturn(Optional.of(request));
        when(requestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static CommercialStockRequestItem item(Long id, Long articleId, int requested, int reserved) {
        CommercialStockRequestItem i = new CommercialStockRequestItem();
        i.setId(id);
        i.setArticleId(articleId);
        i.setItemName("Article " + articleId);
        i.setQuantityRequested(requested);
        i.setQuantityReserved(reserved);
        i.setShortageQuantity(requested - reserved);
        return i;
    }

    @Test
    void stageAndCoverage_followReservations() {
        assertEquals("TO_PREPARE", CommercialStockPreparationService.stage(request));
        assertEquals("PARTIAL", CommercialStockPreparationService.coverage(request));
        request.getItems().forEach(i -> i.setQuantityReserved(0));
        assertEquals("BACKORDER", CommercialStockPreparationService.stage(request));
        assertEquals("NONE", CommercialStockPreparationService.coverage(request));
    }

    @Test
    void prepare_gapWithoutDecision_isRefused() {
        CustomValidationException ex = assertThrows(CustomValidationException.class, () -> service.prepare(3L,
                List.of(new CommercialStockPreparationService.PrepareLine(10L, 3, null, null))));
        assertTrue(ex.getMessage().contains("décision"), ex.getMessage());
        assertEquals(CommercialStockRequestStatus.VALIDATED, request.getStatus());
    }

    @Test
    void prepare_cannotPickMoreThanReserved() {
        assertThrows(CustomValidationException.class, () -> service.prepare(3L,
                List.of(new CommercialStockPreparationService.PrepareLine(11L, 3, null, null))));
    }

    @Test
    void prepare_recordsPickedQuantities_noStockMovement_andTargetedCount() {
        service.prepare(3L, List.of(
                new CommercialStockPreparationService.PrepareLine(10L, 4, "targeted_count", "Un carton abîmé")));

        assertEquals(CommercialStockRequestStatus.PREPARED, request.getStatus());
        assertEquals("mag01", request.getPreparedBy());
        assertEquals(4, request.getItems().get(0).getQuantityPrepared());
        assertEquals("TARGETED_COUNT", request.getItems().get(0).getGapDecision());
        assertEquals(2, request.getItems().get(1).getQuantityPrepared(), "ligne absente : tout le réservé");
        verify(stockCountService).createCampaign(eq(1L), eq(StockCountType.SPOT), any(), isNull(), isNull(), isNull(),
                eq(List.of(7L)), contains("REQ-3"), any(), eq("mag01"));
        verifyNoInteractions(facade);
    }

    @Test
    void handOver_requiresPreparationAndReceiver() {
        assertThrows(CustomValidationException.class, () -> service.handOver(3L, " "));
        assertThrows(CustomValidationException.class, () -> service.handOver(3L, "Kossi"));
    }

    @Test
    void handOver_legacyMirror_goesThroughLegacyFlow() {
        request.setStatus(CommercialStockRequestStatus.PREPARED);
        request.setLegacyCreditRequestId(42L);

        service.handOver(3L, "Kossi A.");

        verify(creditGateway).deliver(42L);
        verify(facade, never()).deliverRequest(anyLong());
        assertEquals("Kossi A.", request.getHandedOverTo());
        assertNotNull(request.getHandedOverAt());
    }

    @Test
    void handOver_nativeRequest_usesUnifiedDelivery() {
        request.setStatus(CommercialStockRequestStatus.PREPARED);

        service.handOver(3L, "Kossi A.");

        verify(facade).deliverRequest(3L);
        verifyNoInteractions(creditGateway);
    }

    @Test
    void priority_requiresReason() {
        assertThrows(CustomValidationException.class, () -> service.setPriority(3L, true, ""));
    }
}
