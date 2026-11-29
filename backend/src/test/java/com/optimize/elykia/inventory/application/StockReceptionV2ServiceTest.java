package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.*;
import com.optimize.elykia.inventory.web.dto.StockReceptionValidateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockReceptionV2ServiceTest {

    @Mock private StockReceptionRepository receptionRepository;
    @Mock private StockReceptionItemRepository itemRepository;
    @Mock private StockReceptionService receptionService;
    @Mock private PurchaseOrderRepository purchaseOrderRepository;
    @Mock private SupplierRepository supplierRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private WarehouseStockReservationRepository reservationRepository;
    @Mock private WarehouseStockService warehouseStockService;
    @Mock private StockV2QueryService queryService;
    @Mock private UserService userService;

    private StockReceptionV2Service service;
    private Articles article;

    @BeforeEach
    void setUp() {
        service = new StockReceptionV2Service(receptionRepository, itemRepository, receptionService, purchaseOrderRepository,
                supplierRepository, articlesRepository, reservationRepository, warehouseStockService, queryService, userService);
        article = new Articles();
        article.setId(7L);
        article.setPurchasePrice(10_000);
        when(articlesRepository.findAllById(any())).thenReturn(List.of(article));
        when(queryService.getSettings(any())).thenReturn(StockSettings.defaults(1L));
        User user = mock(User.class);
        when(user.getUsername()).thenReturn("magasinier");
        when(userService.getCurrentUser()).thenReturn(user);
        when(receptionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(receptionRepository.searchV2(any(), any(), any(), any(), any(), any(), any())).thenReturn(Page.empty());
    }

    private StockReception reception(int received, int rejected, String reason, double price) {
        StockReception r = new StockReception();
        r.setId(5L);
        r.setAgencyId(1L);
        r.setReference("RCP-5");
        r.setStatus(ReceptionStatus.PENDING);
        StockReceptionItem item = new StockReceptionItem();
        item.setId(11L);
        item.setArticle(article);
        item.setUnitPrice(price);
        StockReceptionV2Service.applyQuantities(item, received, rejected, reason);
        r.addItem(item);
        when(receptionRepository.findByIdWithItems(5L)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void acceptedQuantity_isReceivedMinusRejected() {
        StockReceptionItem item = new StockReceptionItem();
        item.setUnitPrice(1_000.0);
        StockReceptionV2Service.applyQuantities(item, 10, 3, " cassé ");
        assertEquals(7, item.getQuantity());
        assertEquals(7, item.getQuantityAccepted());
        assertEquals("cassé", item.getRejectionReason());
        assertEquals(7_000.0, item.getTotalPrice());
        assertThrows(CustomValidationException.class, () -> StockReceptionV2Service.applyQuantities(item, -1, 0, null));
    }

    @Test
    void submit_refusesRejectionWithoutReason() {
        reception(10, 2, null, 10_000);
        CustomValidationException ex = assertThrows(CustomValidationException.class, () -> service.submit(5L));
        assertTrue(ex.getMessage().contains("motif du refus"), ex.getMessage());
    }

    @Test
    void submit_requiresCommentWhenPriceOutOfTolerance() {
        StockReception r = reception(10, 0, null, 13_000); // +30 % > 20 %
        CustomValidationException ex = assertThrows(CustomValidationException.class, () -> service.submit(5L));
        assertTrue(ex.getMessage().contains("hors tolérance"), ex.getMessage());

        r.getItems().iterator().next().setPriceComment("Hausse fournisseur annoncée");
        service.submit(5L);
        assertNotNull(r.getSubmittedAt());
        assertEquals("TO_VALIDATE", StockReceptionV2Service.stage(r));
    }

    @Test
    void validate_requiresSubmission() {
        reception(10, 0, null, 10_000);
        assertThrows(CustomValidationException.class, () -> service.validate(5L));
        verify(receptionService, never()).validateReception(anyLong(), any());
    }

    @Test
    void validate_entersOnlyAcceptedQuantity_andUpdatesPurchaseOrder() {
        StockReception r = reception(10, 2, "Écran fissuré", 10_000);
        r.setSubmittedAt(LocalDateTime.now());
        r.setPurchaseOrderId(9L);
        r.getItems().iterator().next().setPurchaseOrderLineId(90L);
        PurchaseOrder po = new PurchaseOrder();
        po.setStatus(PurchaseOrderStatus.SENT);
        PurchaseOrderLine line = new PurchaseOrderLine();
        line.setId(90L);
        line.setArticleId(7L);
        line.setQuantityOrdered(12);
        line.setQuantityReceived(0);
        po.getLines().add(line);
        when(purchaseOrderRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(po));

        service.validate(5L);

        ArgumentCaptor<StockReceptionValidateRequest> req = ArgumentCaptor.forClass(StockReceptionValidateRequest.class);
        verify(receptionService).validateReception(eq(5L), req.capture());
        assertEquals(10_000.0, req.getValue().getItems().get(0).getUnitPrice());
        assertEquals(8, r.getItems().iterator().next().getQuantity());
        assertEquals(8, line.getQuantityReceived());
        assertEquals(PurchaseOrderStatus.PARTIALLY_RECEIVED, po.getStatus());
    }

    @Test
    void preview_countsBackordersServedAndExpense() {
        reception(10, 2, "Écran fissuré", 10_000);
        when(reservationRepository.sumShortageByAgencyAndArticle(eq(1L), eq(7L), any())).thenReturn(3);

        StockReceptionV2Service.ValidationPreview preview = service.validationPreview(5L);

        assertEquals(8, preview.acceptedUnits());
        assertEquals(2, preview.rejectedUnits());
        assertEquals(3, preview.backorderUnitsServed());
        assertNull(preview.expenseAmount(), "prix masqués sans permission");
    }

    @Test
    void cancelValidated_givesQuantityBackToPurchaseOrder() {
        StockReception r = reception(5, 0, null, 10_000);
        r.setStatus(ReceptionStatus.VALIDATED);
        r.setPurchaseOrderId(9L);
        r.getItems().iterator().next().setPurchaseOrderLineId(90L);
        PurchaseOrder po = new PurchaseOrder();
        po.setStatus(PurchaseOrderStatus.RECEIVED);
        PurchaseOrderLine line = new PurchaseOrderLine();
        line.setId(90L);
        line.setQuantityOrdered(5);
        line.setQuantityReceived(5);
        po.getLines().add(line);
        when(purchaseOrderRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(po));

        service.cancel(5L);

        verify(receptionService).cancelReception(5L);
        assertEquals(0, line.getQuantityReceived());
        assertEquals(PurchaseOrderStatus.SENT, po.getStatus());
    }
}
