package com.optimize.elykia.core.service.stock;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.core.util.UserPermissionConstant;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.dto.stock.LinkedTontineOrderDto;
import com.optimize.elykia.core.entity.stock.StockTontineRequestDeliveryLink;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.repository.StockTontineRequestRepository;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.core.service.accounting.AccountingDayService;
import com.optimize.elykia.core.service.report.PdfHtmlRenderer;
import com.optimize.elykia.core.service.store.ArticlesService;
import com.optimize.elykia.core.service.tontine.TontineStockService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.thymeleaf.TemplateEngine;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockTontineRequestServiceTest {

    @Mock
    private StockTontineRequestRepository repository;
    @Mock
    private StockTontineRequestDeliveryLinkRepository deliveryLinkRepository;
    @Mock
    private UserService userService;
    @Mock
    private User currentUser;
    @Mock
    private TontineStockService tontineStockService;
    @Mock
    private org.springframework.context.ApplicationEventPublisher eventPublisher;
    @Mock
    private ArticlesService articlesService;
    @Mock
    private StockMovementService stockMovementService;
    @Mock
    private StockValuationFacade stockValuationFacade;
    @Mock
    private AccountingDayService accountingDayService;
    @Mock
    private TemplateEngine templateEngine;
    @Mock
    private PdfHtmlRenderer pdfHtmlRenderer;
    @InjectMocks
    private StockTontineRequestService service;

    @Test
    void save_newRequestInitializesLifecycleReferenceFrozenPricesAndTotals() {
        // Given
        Articles requestedArticle = article(7L, null, null, null, null, null, null, null);
        Articles managedArticle = article(7L, "Produit", "Pack", "Elykia", "Familial", 1_500.0, 2_000.0, 800.0);
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(requestedArticle);
        item.setQuantity(3);
        item.setUnitPrice(0.0);
        item.setPurchasePrice(null);
        StockTontineRequest request = new StockTontineRequest();
        request.addItem(item);
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("collecteur.tontine");
        when(articlesService.getById(7L)).thenReturn(managedArticle);
        when(repository.save(request)).thenAnswer(invocation -> {
            request.setId(16L);
            return request;
        });
        when(repository.saveAndFlush(request)).thenReturn(request);

        // When
        StockTontineRequest saved = service.save(request);

        // Then
        assertEquals(request, saved);
        assertEquals(StockRequestStatus.CREATED, request.getStatus());
        assertEquals(LocalDate.now(), request.getRequestDate());
        assertTrue(request.getReference().matches("TRQ-\\d{4}-\\d{2}-00000010"));
        assertEquals(managedArticle, item.getArticle());
        assertEquals("Pack: Elykia Familial Produit", item.getItemName());
        assertEquals(1_500.0, item.getUnitPrice());
        assertEquals(800.0, item.getPurchasePrice());
        assertEquals(4_500.0, request.getTotalSalePrice());
        assertEquals(2_400.0, request.getTotalPurchasePrice());
        assertEquals(request, item.getStockTontineRequest());
        verify(repository).save(request);
    }

    @Test
    void validate_createdRequestMovesItToValidatedAndRecordsTheDate() {
        // Given
        StockTontineRequest request = request(12L, StockRequestStatus.CREATED);
        when(repository.findByIdWithItems(12L)).thenReturn(Optional.of(request));

        // When
        service.validate(12L);

        // Then
        assertEquals(StockRequestStatus.VALIDATED, request.getStatus());
        assertEquals(LocalDate.now(), request.getValidationDate());
        verify(repository).saveAndFlush(request);
    }

    @Test
    void validate_nonCreatedRequestIsRejectedWithoutPersistence() {
        // Given
        StockTontineRequest request = request(12L, StockRequestStatus.DELIVERED);
        when(repository.findByIdWithItems(12L)).thenReturn(Optional.of(request));

        // When
        CustomValidationException exception = assertThrows(CustomValidationException.class, () -> service.validate(12L));

        // Then
        assertTrue(exception.getMessage().contains("CREATED"));
        verify(repository).findByIdWithItems(12L);
    }

    @Test
    void deliver_nonValidatedRequestIsRejectedBeforeAnyStockOperation() {
        // Given
        StockTontineRequest request = request(20L, StockRequestStatus.CREATED);
        when(repository.findByIdForUpdate(20L)).thenReturn(Optional.of(request));

        // When
        CustomValidationException exception = assertThrows(CustomValidationException.class, () -> service.deliver(20L));

        // Then
        assertNotNull(exception);
        assertTrue(exception.getMessage().contains("VALIDATED"));
        verify(repository).findByIdForUpdate(20L);
    }

    @Test
    void cancelRequest_deliveredRequestIsRejectedWithoutChangingItsStatus() {
        StockTontineRequest request = request(21L, StockRequestStatus.DELIVERED);
        when(repository.findByIdWithItems(21L)).thenReturn(Optional.of(request));

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.cancelRequest(21L));

        assertTrue(exception.getMessage().contains("livrée"));
        assertEquals(StockRequestStatus.DELIVERED, request.getStatus());
    }

    @Test
    void cancelRequest_validatedRequestWithoutPermissionIsRejected() {
        StockTontineRequest request = request(22L, StockRequestStatus.VALIDATED);
        when(repository.findByIdWithItems(22L)).thenReturn(Optional.of(request));
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getPermissions()).thenReturn(Set.of());

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.cancelRequest(22L));

        assertTrue(exception.getMessage().contains("droit"));
        assertEquals(StockRequestStatus.VALIDATED, request.getStatus());
    }

    @Test
    void cancelRequest_validatedRequestWithPermissionIsCancelled() {
        StockTontineRequest request = request(23L, StockRequestStatus.VALIDATED);
        when(repository.findByIdWithItems(23L)).thenReturn(Optional.of(request));
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getPermissions()).thenReturn(Set.of(
                new UserPermission(UserPermissionConstant.CANCEL_VALIDATED_STOCK_REQUEST)));
        when(repository.saveAndFlush(request)).thenReturn(request);

        service.cancelRequest(23L);

        assertEquals(StockRequestStatus.CANCELLED, request.getStatus());
        verify(repository).saveAndFlush(request);
    }

    @Test
    void getByIdReturnsTheLinkedOrdersMissingFromTheEntity() {
        service.setDeliveryLinkRepository(deliveryLinkRepository);
        StockTontineRequest request = request(4L, StockRequestStatus.VALIDATED);
        when(repository.findByIdWithItems(4L)).thenReturn(Optional.of(request));
        when(repository.findById(4L)).thenReturn(Optional.of(request));
        when(deliveryLinkRepository.findLinkedOrders(4L)).thenReturn(List.of(link()));

        StockTontineRequest loaded = service.getById(4L);

        assertEquals(List.of("LIV-12"), loaded.getLinkedOrderReferences());
        LinkedTontineOrderDto order = loaded.getLinkedOrders().get(0);
        assertEquals(12L, order.getDeliveryId());
        assertEquals(8L, order.getMemberId());
        assertEquals("Awa Koffi", order.getClientName());
        assertEquals("PENDING", order.getStatus());
        assertEquals(LocalDate.of(2026, 12, 20), order.getPlannedDeliveryDate());
    }

    @Test
    void linkedOrdersMarksACancelledOrder() {
        service.setDeliveryLinkRepository(deliveryLinkRepository);
        StockTontineRequest request = request(4L, StockRequestStatus.VALIDATED);
        when(repository.findById(4L)).thenReturn(Optional.of(request));
        StockTontineRequestDeliveryLink link = link();
        link.getDelivery().setOrderStatus(TontineDeliveryOrderStatus.CANCELLED);
        when(deliveryLinkRepository.findLinkedOrders(4L)).thenReturn(List.of(link));

        assertEquals("CANCELLED", service.linkedOrders(4L).get(0).getStatus());
    }

    private static StockTontineRequestDeliveryLink link() {
        Client client = new Client();
        client.setFirstname("Awa");
        client.setLastname("Koffi");
        TontineMember member = new TontineMember();
        member.setId(8L);
        member.setClient(client);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);
        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(12L);
        delivery.setReference("LIV-12");
        delivery.setTontineMember(member);
        delivery.setOrderStatus(TontineDeliveryOrderStatus.OPEN);
        delivery.setPlannedDeliveryDate(LocalDate.of(2026, 12, 20));
        StockTontineRequestDeliveryLink link = new StockTontineRequestDeliveryLink();
        link.setDelivery(delivery);
        return link;
    }

    private Articles article(Long id, String name, String type, String marque, String model,
            Double sellingPrice, Double creditSalePrice, Double purchasePrice) {
        Articles article = new Articles();
        article.setId(id);
        article.setName(name);
        article.setType(type);
        article.setMarque(marque);
        article.setModel(model);
        if (sellingPrice != null) {
            article.setSellingPrice(sellingPrice);
        }
        if (creditSalePrice != null) {
            article.setCreditSalePrice(creditSalePrice);
        }
        if (purchasePrice != null) {
            article.setPurchasePrice(purchasePrice);
        }
        return article;
    }

    private StockTontineRequest request(Long id, StockRequestStatus status) {
        StockTontineRequest request = new StockTontineRequest();
        request.setId(id);
        request.setStatus(status);
        return request;
    }
}
