package com.optimize.elykia.sale.application;

import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.sale.web.dto.DashboardKpiDto;
import com.optimize.elykia.sale.web.dto.OrderDto;
import com.optimize.elykia.sale.web.dto.OrderItemDto;
import com.optimize.elykia.sale.web.dto.UpdateOrderStatusDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.Order;
import com.optimize.elykia.sale.domain.OrderItem;
import com.optimize.elykia.notification.api.AppNotificationType;
import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.event.OrderCreatedEvent;
import com.optimize.elykia.sale.infrastructure.persistence.OrderItemRepository;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
import com.optimize.elykia.sale.infrastructure.persistence.OrderStatusHistoryRepository;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.shared.security.UserProfilConstant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import static org.mockito.ArgumentMatchers.isNull;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private ClientService clientService;
    @Mock private ArticlesService articlesService;
    @Mock private OrderStatusHistoryService historyService;
    @Mock private UserService userService;
    @Mock private CreditService creditService;
    @Mock private OrderStatusHistoryRepository orderStatusHistoryRepository;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private AppNotificationFacade appNotificationService;
    @Mock private com.optimize.elykia.sale.api.OrderCustomerNotificationPort customerNotificationService;
    @Mock private com.optimize.elykia.sale.infrastructure.persistence.StockRequestOrderLinkRepository stockRequestOrderLinkRepository;
    @Mock private Client client;
    @Mock private User currentUser;

    @Test
    void createOrder_staff_freezesPricesPublishesEventAndDoesNotNotifyStaff() {
        // Given
        OrderService service = service();
        Articles firstArticle = article(1L, 1_200.0, 700.0);
        Articles secondArticle = article(2L, 1_500.0, 900.0);
        OrderDto dto = orderDto(9L, item(1L, 2), item(2L, 1));
        when(clientService.getById(9L)).thenReturn(client);
        when(client.getId()).thenReturn(9L);
        when(client.getCollector()).thenReturn("commercial.a");
        when(articlesService.getById(1L)).thenReturn(firstArticle);
        when(articlesService.getById(2L)).thenReturn(secondArticle);
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            saved.setId(71L);
            return saved;
        });
        ArgumentCaptor<OrderCreatedEvent> eventCaptor = ArgumentCaptor.forClass(OrderCreatedEvent.class);

        // When
        Order saved = service.createOrder(dto);

        // Then
        assertEquals(71L, saved.getId());
        assertSame(client, saved.getClient());
        assertEquals(OrderStatus.PENDING, saved.getStatus());
        assertEquals(com.optimize.elykia.sale.domain.OrderSource.STAFF, saved.getSource());
        assertEquals(3_900.0, saved.getTotalAmount());
        assertEquals(2_300.0, saved.getTotalPurchasePrice());
        assertEquals(2, saved.getItems().size());
        assertTrue(saved.getItems().stream().allMatch(orderItem -> orderItem.getOrder() == saved));
        assertEquals(1_200.0, saved.getItems().stream()
                .filter(orderItem -> orderItem.getArticle().getId().equals(1L)).findFirst().orElseThrow().getUnitPrice());
        verify(clientService).updateOrderStatus(9L, Boolean.TRUE);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(3_900.0, eventCaptor.getValue().getAmount());
        assertEquals("commercial.a", eventCaptor.getValue().getCollector());
        assertEquals(71L, eventCaptor.getValue().getOrderId());
        verify(appNotificationService, never()).createCustomerOrder(any());
    }

    @Test
    void createOrder_customerSpace_notifiesStaff() {
        OrderService service = service();
        Articles article = article(1L, 1_200.0, 700.0);
        OrderDto dto = orderDto(9L, item(1L, 1));
        when(clientService.getById(9L)).thenReturn(client);
        when(client.getId()).thenReturn(9L);
        when(client.getCollector()).thenReturn("commercial.a");
        when(articlesService.getById(1L)).thenReturn(article);
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order saved = invocation.getArgument(0);
            saved.setId(72L);
            return saved;
        });

        Order saved = service.createOrder(dto, com.optimize.elykia.sale.domain.OrderSource.CUSTOMER_SPACE);

        assertEquals(com.optimize.elykia.sale.domain.OrderSource.CUSTOMER_SPACE, saved.getSource());
        ArgumentCaptor<com.optimize.elykia.notification.api.CustomerOrderNotificationCommand> notifCaptor =
                ArgumentCaptor.forClass(com.optimize.elykia.notification.api.CustomerOrderNotificationCommand.class);
        verify(appNotificationService).createCustomerOrder(notifCaptor.capture());
        assertEquals(72L, notifCaptor.getValue().orderId());
        assertEquals(9L, notifCaptor.getValue().clientId());
        assertEquals("commercial.a", notifCaptor.getValue().targetCollector());
    }

    @Test
    void updateOrderStatus_pendingToAccepted_resolvesCustomerOrderNotification() {
        OrderService service = service();
        Order order = pendingOrder(31L, "commercial.a");
        User staff = staffUser("gestionnaire.a");
        when(userService.getCurrentUser()).thenReturn(staff);
        when(orderRepository.findById(31L)).thenReturn(Optional.of(order));
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateOrderStatusDto dto = new UpdateOrderStatusDto();
        dto.setOrderIds(List.of(31L));
        dto.setNewStatus(OrderStatus.ACCEPTED);

        List<Order> updated = service.updateOrderStatus(dto);

        assertEquals(1, updated.size());
        assertEquals(OrderStatus.ACCEPTED, updated.get(0).getStatus());
        verify(historyService).createHistory(order, OrderStatus.PENDING, OrderStatus.ACCEPTED, "gestionnaire.a");
        verify(appNotificationService).resolveByTypeAndEntityId(AppNotificationType.CUSTOMER_ORDER, 31L);
    }

    @Test
    void acceptPendingOrders_acceptsOnlyTheFilteredPendingPage() {
        OrderService service = service();
        Order order = pendingOrder(31L, "commercial.a");
        User staff = staffUser("gestionnaire.a");
        when(userService.getCurrentUser()).thenReturn(staff);
        when(orderRepository.searchOrders(
                eq(List.of(OrderStatus.PENDING)), isNull(), eq("commercial.a"), eq("Dupont"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(order)));
        when(orderRepository.findById(31L)).thenReturn(Optional.of(order));
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        int accepted = service.acceptPendingOrders(null, "commercial.a", "Dupont");

        assertEquals(1, accepted);
        assertEquals(OrderStatus.ACCEPTED, order.getStatus());
    }

    @Test
    void acceptPendingOrders_promoterIsLimitedToOwnPortfolio() {
        OrderService service = service();
        User promoter = promoterUser("commercial.a");
        when(userService.getCurrentUser()).thenReturn(promoter);
        when(orderRepository.searchOrders(
                eq(List.of(OrderStatus.PENDING)), isNull(), eq("commercial.a"), eq(""), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        int accepted = service.acceptPendingOrders(null, "commercial.other", "  ");

        assertEquals(0, accepted);
        verify(orderRepository).searchOrders(
                eq(List.of(OrderStatus.PENDING)), isNull(), eq("commercial.a"), eq(""), any(Pageable.class));
    }

    @Test
    void updateOrderStatus_rejectsForeignPromoter() {
        OrderService service = service();
        Order order = pendingOrder(31L, "commercial.other");
        User promoter = promoterUser("commercial.a");
        when(userService.getCurrentUser()).thenReturn(promoter);
        when(orderRepository.findById(31L)).thenReturn(Optional.of(order));

        UpdateOrderStatusDto dto = new UpdateOrderStatusDto();
        dto.setOrderIds(List.of(31L));
        dto.setNewStatus(OrderStatus.ACCEPTED);

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.updateOrderStatus(dto));
        assertTrue(exception.getMessage().contains("Accès non autorisé"));
        verify(appNotificationService, never()).resolveByTypeAndEntityId(any(), any());
        verify(historyService, never()).createHistory(any(), any(), any(), any());
    }

    @Test
    void updateOrderStatus_allowsMatchingPromoterAndResolvesNotification() {
        OrderService service = service();
        Order order = pendingOrder(44L, "commercial.a");
        User promoter = promoterUser("commercial.a");
        when(userService.getCurrentUser()).thenReturn(promoter);
        when(orderRepository.findById(44L)).thenReturn(Optional.of(order));
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateOrderStatusDto dto = new UpdateOrderStatusDto();
        dto.setOrderIds(List.of(44L));
        dto.setNewStatus(OrderStatus.ACCEPTED);

        List<Order> updated = service.updateOrderStatus(dto);

        assertEquals(OrderStatus.ACCEPTED, updated.get(0).getStatus());
        verify(appNotificationService).resolveByTypeAndEntityId(AppNotificationType.CUSTOMER_ORDER, 44L);
    }

    @Test
    void getAllOrders_usesCollectorFilterForPromoter() {
        OrderService service = service();
        Pageable pageable = PageRequest.of(0, 10);
        Order order = pendingOrder(9L, "commercial.a");
        Page<Order> page = new PageImpl<>(List.of(order), pageable, 1);
        User promoter = promoterUser("commercial.a");
        when(userService.getCurrentUser()).thenReturn(promoter);
        when(orderRepository.searchOrders(List.of(OrderStatus.PENDING), null, "commercial.a", "", pageable))
                .thenReturn(page);

        Page<Order> result = service.getAllOrders(null, pageable);

        assertEquals(1, result.getTotalElements());
        verify(orderRepository).searchOrders(List.of(OrderStatus.PENDING), null, "commercial.a", "", pageable);
        verify(orderRepository, never()).findByStatus(any(), any());
    }

    @Test
    void getAllOrders_usesStatusFilterForStaff() {
        OrderService service = service();
        Pageable pageable = PageRequest.of(0, 10);
        Order order = pendingOrder(9L, "commercial.a");
        Page<Order> page = new PageImpl<>(List.of(order), pageable, 1);
        User staff = staffUser("secretary.a");
        when(userService.getCurrentUser()).thenReturn(staff);
        when(orderRepository.searchOrders(List.of(OrderStatus.ACCEPTED), null, "", "", pageable))
                .thenReturn(page);

        Page<Order> result = service.getAllOrders(OrderStatus.ACCEPTED, pageable);

        assertEquals(1, result.getTotalElements());
        verify(orderRepository).searchOrders(List.of(OrderStatus.ACCEPTED), null, "", "", pageable);
        verify(orderRepository, never()).findByStatusAndClientCollector(any(), any(), any());
    }

    @Test
    void updateOrderStatus_rejectsDenyForPromoter() {
        OrderService service = service();
        Order order = pendingOrder(44L, "commercial.a");
        User promoter = promoterUser("commercial.a");
        when(userService.getCurrentUser()).thenReturn(promoter);
        when(orderRepository.findById(44L)).thenReturn(Optional.of(order));
        UpdateOrderStatusDto dto = new UpdateOrderStatusDto();
        dto.setOrderIds(List.of(44L));
        dto.setNewStatus(OrderStatus.DENIED);

        assertThrows(CustomValidationException.class, () -> service.updateOrderStatus(dto));
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @Test
    void updateOrderStatus_allowsDenyForGestionnaire() {
        OrderService service = service();
        Order order = pendingOrder(44L, "commercial.a");
        User manager = gestionnaireUser("ges.a");
        when(userService.getCurrentUser()).thenReturn(manager);
        when(orderRepository.findById(44L)).thenReturn(Optional.of(order));
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
        UpdateOrderStatusDto dto = new UpdateOrderStatusDto();
        dto.setOrderIds(List.of(44L));
        dto.setNewStatus(OrderStatus.DENIED);

        List<Order> updated = service.updateOrderStatus(dto);

        assertEquals(OrderStatus.DENIED, updated.get(0).getStatus());
    }

    @Test
    void updateOrderStatus_allowsCancelForCollectorAndRejectsOtherStaff() {
        OrderService service = service();
        Order order = pendingOrder(44L, "commercial.a");
        order.setCreatedBy("author.a");
        when(orderRepository.findById(44L)).thenReturn(Optional.of(order));
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User promoter = promoterUser("commercial.a");
        when(userService.getCurrentUser()).thenReturn(promoter);
        UpdateOrderStatusDto cancel = new UpdateOrderStatusDto();
        cancel.setOrderIds(List.of(44L));
        cancel.setNewStatus(OrderStatus.CANCEL);
        assertEquals(OrderStatus.CANCEL, service.updateOrderStatus(cancel).get(0).getStatus());

        order.setStatus(OrderStatus.PENDING);
        User secretary = staffUser("secretary.a");
        when(userService.getCurrentUser()).thenReturn(secretary);
        assertThrows(CustomValidationException.class, () -> service.updateOrderStatus(cancel));
    }

    @Test
    void getOrderKpis_zeroProcessedAndNoPending_setsRatesAndAverageToZero() {
        OrderService service = service();
        when(orderRepository.countByStatus(OrderStatus.PENDING)).thenReturn(0L);
        when(orderRepository.sumTotalAmountByStatus(OrderStatus.PENDING)).thenReturn(0.0);
        when(orderRepository.sumTotalAmountByStatus(OrderStatus.ACCEPTED)).thenReturn(0.0);
        when(orderRepository.sumTotalPurchasePriceByStatus(OrderStatus.PENDING)).thenReturn(0.0);
        when(orderStatusHistoryRepository.countByNewStatusAndChangeTimestampBetween(eq(OrderStatus.ACCEPTED), any(), any()))
                .thenReturn(0L);
        when(orderStatusHistoryRepository.countByNewStatusAndChangeTimestampBetween(eq(OrderStatus.DENIED), any(), any()))
                .thenReturn(0L);
        when(orderStatusHistoryRepository.countByNewStatusAndChangeTimestampBetween(eq(OrderStatus.CANCEL), any(), any()))
                .thenReturn(0L);
        when(orderStatusHistoryRepository.sumTotalAmountForNewStatusBetween(eq(OrderStatus.SOLD), any(), any()))
                .thenReturn(0.0);

        DashboardKpiDto kpis = service.getOrderKpis();

        assertEquals(0, kpis.getPendingOrders());
        assertEquals(0.0, kpis.getAcceptanceRate());
        assertEquals(0.0, kpis.getDenialRate());
        assertEquals(0.0, kpis.getAverageOrderValue());
    }

    @Test
    void getAcceptedArticleSummary_routesByCommercialFilter() {
        OrderService service = service();
        Pageable pageable = PageRequest.of(0, 5);
        when(orderItemRepository.findAggregatedByArticleAndStatusAndCommercial(
                OrderStatus.ACCEPTED, "commercial.a", pageable)).thenReturn(Page.empty(pageable));
        when(orderItemRepository.findAggregatedByArticleAndStatus(OrderStatus.ACCEPTED, pageable))
                .thenReturn(Page.empty(pageable));

        assertTrue(service.getAcceptedArticleSummary("commercial.a", pageable).isEmpty());
        assertTrue(service.getAcceptedArticleSummary("  ", pageable).isEmpty());
        verify(orderItemRepository).findAggregatedByArticleAndStatusAndCommercial(
                OrderStatus.ACCEPTED, "commercial.a", pageable);
        verify(orderItemRepository).findAggregatedByArticleAndStatus(OrderStatus.ACCEPTED, pageable);
    }

    @Test
    void soldOrder_transformsOnlyAcceptedOrderAndUpdatesHistoryClientAndCreditState() throws Exception {
        // Given
        OrderService service = service();
        Order order = new Order();
        order.setId(31L);
        order.setStatus(OrderStatus.ACCEPTED);
        order.setClient(client);
        when(client.getId()).thenReturn(9L);
        Credit credit = new Credit();
        credit.setId(501L);
        when(orderRepository.findById(31L)).thenReturn(Optional.of(order));
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("gestionnaire.a");
        when(creditService.transformOrderToCredit(order)).thenReturn(501L);
        when(creditService.getById(501L)).thenReturn(credit);

        // When
        Credit returned = service.soldOrder(31L);

        // Then
        assertSame(credit, returned);
        assertEquals(OrderStatus.SOLD, order.getStatus());
        verify(historyService).createHistory(order, OrderStatus.ACCEPTED, OrderStatus.SOLD, "gestionnaire.a");
        verify(clientService).updateOrderStatus(9L, Boolean.FALSE);
    }

    @Test
    void soldOrder_rejectsPendingOrderBeforeCreditTransformationOrClientMutation() {
        // Given
        OrderService service = service();
        Order order = new Order();
        order.setStatus(OrderStatus.PENDING);
        when(orderRepository.findById(31L)).thenReturn(Optional.of(order));
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("gestionnaire.a");

        // When
        CustomValidationException exception = assertThrows(CustomValidationException.class, () -> service.soldOrder(31L));

        // Then
        assertTrue(exception.getMessage().contains("acceptées"));
        verify(creditService, never()).transformOrderToCredit(any());
        verify(historyService, never()).createHistory(any(), any(), any(), any());
        verify(clientService, never()).updateOrderStatus(any(), any());
    }

    @Test
    void getOrderKpis_calculatesPipelineRatesAverageOrderAndPotentialProfit() {
        // Given
        OrderService service = service();
        when(orderRepository.countByStatus(OrderStatus.PENDING)).thenReturn(4L);
        when(orderRepository.sumTotalAmountByStatus(OrderStatus.PENDING)).thenReturn(8_000.0);
        when(orderRepository.sumTotalAmountByStatus(OrderStatus.ACCEPTED)).thenReturn(3_000.0);
        when(orderRepository.sumTotalPurchasePriceByStatus(OrderStatus.PENDING)).thenReturn(5_000.0);
        when(orderStatusHistoryRepository.countByNewStatusAndChangeTimestampBetween(eq(OrderStatus.ACCEPTED), any(), any()))
                .thenReturn(6L);
        when(orderStatusHistoryRepository.countByNewStatusAndChangeTimestampBetween(eq(OrderStatus.DENIED), any(), any()))
                .thenReturn(2L);
        when(orderStatusHistoryRepository.countByNewStatusAndChangeTimestampBetween(eq(OrderStatus.CANCEL), any(), any()))
                .thenReturn(2L);
        when(orderStatusHistoryRepository.sumTotalAmountForNewStatusBetween(eq(OrderStatus.SOLD), any(), any()))
                .thenReturn(12_500.0);

        // When
        DashboardKpiDto kpis = service.getOrderKpis();

        // Then
        assertEquals(4, kpis.getPendingOrders());
        assertEquals(8_000.0, kpis.getPotentialValue());
        assertEquals(3_000.0, kpis.getAcceptedPipelineValue());
        assertEquals(60.0, kpis.getAcceptanceRate());
        assertEquals(40.0, kpis.getDenialRate());
        assertEquals(2_000.0, kpis.getAverageOrderValue());
        assertEquals(12_500.0, kpis.getSoldValueLast30Days());
        assertEquals(3_000.0, kpis.getPotentialProfit());
    }

    @Test
    void restockKeepsWhatAcceptedOrdersAlreadyReservedAndNeverReadsTheArticleColumn() {
        OrderService service = service();
        com.optimize.elykia.inventory.api.WarehouseStockPort warehouse =
                mock(com.optimize.elykia.inventory.api.WarehouseStockPort.class);
        service.setWarehouseStockPort(warehouse);
        Articles covered = article(1L, 1_000.0, 500.0);
        covered.setStockQuantity(0);
        Articles short_ = article(2L, 1_000.0, 500.0);
        short_.setStockQuantity(999);
        when(orderItemRepository.findLinesByOrderStatus(OrderStatus.ACCEPTED))
                .thenReturn(List.of(acceptedLine(10L, covered, 3), acceptedLine(11L, short_, 5)));
        when(warehouse.getOpenReservedQuantity(
                com.optimize.elykia.inventory.domain.WarehouseReservationType.CUSTOMER_ORDER, 10L, 1L)).thenReturn(3);
        when(warehouse.getTotalAvailableAcrossAgencies(1L)).thenReturn(0);
        when(warehouse.getTotalAvailableAcrossAgencies(2L)).thenReturn(1);

        var shortages = service.getRestockNeededReportData();

        assertEquals(1, shortages.size());
        assertSame(short_, shortages.get(0).getArticle());
        assertEquals(1, shortages.get(0).getCurrentStock());
        assertEquals(4L, shortages.get(0).getDifference());
    }

    @Test
    void restockWithoutWarehouseStockIsRefusedInsteadOfShowingZero() {
        org.junit.jupiter.api.Assertions.assertThrows(
                com.optimize.common.entities.exception.CustomValidationException.class,
                () -> service().getRestockNeededReportData());
    }

    private com.optimize.elykia.sale.domain.OrderItem acceptedLine(Long orderId, Articles article, int quantity) {
        Order order = pendingOrder(orderId, "commercial.a");
        order.setStatus(OrderStatus.ACCEPTED);
        com.optimize.elykia.sale.domain.OrderItem line = new com.optimize.elykia.sale.domain.OrderItem();
        line.setOrder(order);
        line.setArticle(article);
        line.setQuantity(quantity);
        return line;
    }

    private OrderService service() {
        OrderService service = new OrderService(orderRepository, orderItemRepository, clientService, articlesService, historyService,
                userService, creditService, orderStatusHistoryRepository, eventPublisher, appNotificationService,
                customerNotificationService, stockRequestOrderLinkRepository);
        service.setPortfolioAccessPort(org.mockito.Mockito.mock(com.optimize.elykia.client.api.CommercialPortfolioAccessPort.class));
        User staff = org.mockito.Mockito.mock(User.class);
        org.mockito.Mockito.lenient().when(staff.is("PROMOTER")).thenReturn(false);
        org.mockito.Mockito.lenient().when(userService.getCurrentUser()).thenReturn(staff);
        return service;
    }

    private Articles article(Long id, double creditSalePrice, double purchasePrice) {
        Articles article = new Articles();
        article.setId(id);
        article.setCreditSalePrice(creditSalePrice);
        article.setPurchasePrice(purchasePrice);
        return article;
    }

    private OrderDto orderDto(Long clientId, OrderItemDto... items) {
        OrderDto dto = new OrderDto();
        dto.setClientId(clientId);
        dto.setItems(new LinkedHashSet<>(Set.of(items)));
        return dto;
    }

    private OrderItemDto item(Long articleId, int quantity) {
        OrderItemDto item = new OrderItemDto();
        item.setArticleId(articleId);
        item.setQuantity(quantity);
        return item;
    }

    private Order pendingOrder(Long id, String collector) {
        Order order = new Order();
        order.setId(id);
        order.setStatus(OrderStatus.PENDING);
        order.setItems(new HashSet<>());
        Client orderClient = new Client();
        orderClient.setId(9L);
        orderClient.setCollector(collector);
        order.setClient(orderClient);
        return order;
    }

    private User staffUser(String username) {
        User user = mock(User.class);
        lenient().when(user.getUsername()).thenReturn(username);
        lenient().when(user.is(UserProfilConstant.SECRETARY)).thenReturn(true);
        lenient().when(user.is(UserProfilConstant.GESTIONNAIRE)).thenReturn(false);
        lenient().when(user.is(UserProfilConstant.ADMIN)).thenReturn(false);
        when(user.is(UserProfilConstant.PROMOTER)).thenReturn(false);
        return user;
    }

    private User gestionnaireUser(String username) {
        User user = mock(User.class);
        when(user.getUsername()).thenReturn(username);
        lenient().when(user.is(UserProfilConstant.PROMOTER)).thenReturn(false);
        when(user.is(UserProfilConstant.GESTIONNAIRE)).thenReturn(true);
        lenient().when(user.is(UserProfilConstant.ADMIN)).thenReturn(false);
        lenient().when(user.is(UserProfilConstant.SU)).thenReturn(false);
        return user;
    }

    private User promoterUser(String username) {
        User user = mock(User.class);
        when(user.getUsername()).thenReturn(username);
        lenient().when(user.is(UserProfilConstant.SECRETARY)).thenReturn(false);
        lenient().when(user.is(UserProfilConstant.GESTIONNAIRE)).thenReturn(false);
        lenient().when(user.is(UserProfilConstant.ADMIN)).thenReturn(false);
        when(user.is(UserProfilConstant.PROMOTER)).thenReturn(true);
        return user;
    }
}
