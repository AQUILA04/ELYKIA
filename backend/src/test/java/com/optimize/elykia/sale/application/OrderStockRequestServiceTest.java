package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.domain.Order;
import com.optimize.elykia.sale.domain.OrderItem;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.sale.domain.StockRequestOrderLink;
import com.optimize.elykia.sale.web.dto.PendingOrderStockPreviewDto;
import com.optimize.elykia.sale.domain.OrderSource;
import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
import com.optimize.elykia.sale.infrastructure.persistence.StockRequestOrderLinkRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class OrderStockRequestServiceTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderService orderService;
    @Mock private CommercialStockRequestFacade commercialStockRequestFacade;
    @Mock private StockRequestOrderLinkRepository linkRepository;
    @Mock private UserService userService;

    @InjectMocks
    private OrderStockRequestService service;

    @Test
    void createFromOrders_groupsByCollectorAndSumsQuantities() {
        User staff = staffUser();
        when(userService.getCurrentUser()).thenReturn(staff);

        Articles articleA = article(1L);
        Articles articleB = article(2L);
        Order order1 = order(10L, OrderStatus.PENDING, "commercial.a",
                item(articleA, 2), item(articleB, 1));
        Order order2 = order(11L, OrderStatus.ACCEPTED, "commercial.a",
                item(articleA, 3));
        Order order3 = order(12L, OrderStatus.PENDING, "commercial.b",
                item(articleA, 1));

        when(orderRepository.findById(10L)).thenReturn(Optional.of(order1));
        when(orderRepository.findById(11L)).thenReturn(Optional.of(order2));
        when(orderRepository.findById(12L)).thenReturn(Optional.of(order3));
        when(linkRepository.existsActiveForOrder(eq(10L), any())).thenReturn(false);
        when(linkRepository.existsActiveForOrder(eq(11L), any())).thenReturn(false);
        when(linkRepository.existsActiveForOrder(eq(12L), any())).thenReturn(false);
        when(linkRepository.existsUnifiedLinkForOrder(any())).thenReturn(false);

        when(commercialStockRequestFacade.createRequest(any()))
                .thenAnswer(invocation -> {
                    CommercialStockRequestFacade.CreateRequestCommand cmd = invocation.getArgument(0);
                    long id = "commercial.a".equals(cmd.commercialUsername()) ? 100L : 200L;
                    return new CommercialStockRequestFacade.CommercialStockRequestView(
                            id, "REQ-" + id, 1L, cmd.commercialUsername(), StockActivityType.CREDIT, null,
                            com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.CREATED,
                            null, null, null, null, 0, 0, cmd.note(), null, null, null, List.of());
                });
        when(linkRepository.save(any(StockRequestOrderLink.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        List<CommercialStockRequestFacade.CommercialStockRequestView> created =
                service.createFromOrders(List.of(10L, 11L, 12L), false);

        assertEquals(2, created.size());
        verify(commercialStockRequestFacade, times(2)).createRequest(any());
        verify(linkRepository, times(3)).save(any(StockRequestOrderLink.class));

        ArgumentCaptor<CommercialStockRequestFacade.CreateRequestCommand> requestCaptor =
                ArgumentCaptor.forClass(CommercialStockRequestFacade.CreateRequestCommand.class);
        verify(commercialStockRequestFacade, times(2)).createRequest(requestCaptor.capture());
        CommercialStockRequestFacade.CreateRequestCommand forA = requestCaptor.getAllValues().stream()
                .filter(r -> "commercial.a".equals(r.commercialUsername())).findFirst().orElseThrow();
        assertEquals(2, forA.items().size());
        int qtyA = forA.items().stream()
                .filter(i -> i.articleId().equals(1L)).findFirst().orElseThrow().quantity();
        int qtyB = forA.items().stream()
                .filter(i -> i.articleId().equals(2L)).findFirst().orElseThrow().quantity();
        assertEquals(5, qtyA);
        assertEquals(1, qtyB);
        assertTrue(forA.note().contains("CMD-10"));
        assertTrue(forA.note().contains("CMD-11"));
    }

    @Test
    void createFromOrders_rejectsNonEligibleStatus() {
        User staff = staffUser();
        when(userService.getCurrentUser()).thenReturn(staff);
        Order sold = order(5L, OrderStatus.SOLD, "commercial.a", item(article(1L), 1));
        when(orderRepository.findById(5L)).thenReturn(Optional.of(sold));

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.createFromOrders(List.of(5L), false));
        assertTrue(ex.getMessage().contains("en attente ou validées"));
        verify(commercialStockRequestFacade, never()).createRequest(any());
    }

    @Test
    void createFromOrders_rejectsWhenActiveStockRequestExists() {
        User staff = staffUser();
        when(userService.getCurrentUser()).thenReturn(staff);
        Order pending = order(5L, OrderStatus.PENDING, "commercial.a", item(article(1L), 1));
        when(orderRepository.findById(5L)).thenReturn(Optional.of(pending));
        when(linkRepository.existsActiveForOrder(eq(5L), any())).thenReturn(true);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.createFromOrders(List.of(5L), false));
        assertTrue(ex.getMessage().contains("déjà liée"));
        verify(commercialStockRequestFacade, never()).createRequest(any());
    }

    @Test
    void createFromOrders_rejectsUserWithoutPermission() {
        User staff = org.mockito.Mockito.mock(User.class);
        when(staff.getPermissions()).thenReturn(Set.of());
        when(userService.getCurrentUser()).thenReturn(staff);

        assertThrows(CustomValidationException.class, () -> service.createFromOrders(List.of(10L), false));
        verify(orderRepository, never()).findById(any());
    }

    @Test
    void createFromPending_groupsEveryPendingOrderByCollector() {
        User staff = staffUser();
        when(userService.getCurrentUser()).thenReturn(staff);
        Order order1 = order(10L, OrderStatus.PENDING, "commercial.a", item(article(1L), 2));
        Order order2 = order(12L, OrderStatus.PENDING, "commercial.b", item(article(1L), 1));
        when(orderRepository.findEligiblePendingForStockRequest(
                eq(OrderStatus.PENDING), isNull(), eq(""), any()))
                .thenReturn(List.of(order1, order2));
        when(commercialStockRequestFacade.createRequest(any()))
                .thenAnswer(invocation -> {
                    CommercialStockRequestFacade.CreateRequestCommand cmd = invocation.getArgument(0);
                    return new CommercialStockRequestFacade.CommercialStockRequestView(
                            1L, "REQ-1", 1L, cmd.commercialUsername(), StockActivityType.CREDIT, null,
                            com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.CREATED,
                            null, null, null, null, 0, 0, cmd.note(), null, null, null, List.of());
                });
        when(linkRepository.save(any(StockRequestOrderLink.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(linkRepository.existsUnifiedLinkForOrder(any())).thenReturn(false);

        List<CommercialStockRequestFacade.CommercialStockRequestView> created = service.createFromPending(null, false);

        assertEquals(2, created.size());
        verify(commercialStockRequestFacade, times(2)).createRequest(any());
    }

    @Test
    void createFromPending_limitsPromoterToOwnOrders() {
        User promoter = staffUser();
        when(promoter.is(UserProfilConstant.PROMOTER)).thenReturn(true);
        when(promoter.getUsername()).thenReturn("commercial.a");
        when(userService.getCurrentUser()).thenReturn(promoter);
        Order own = order(10L, OrderStatus.PENDING, "commercial.a", item(article(1L), 2));
        when(orderRepository.findEligiblePendingForStockRequest(
                eq(OrderStatus.PENDING), eq(OrderSource.CUSTOMER_SPACE), eq("commercial.a"), any()))
                .thenReturn(List.of(own));
        when(commercialStockRequestFacade.createRequest(any()))
                .thenAnswer(invocation -> {
                    CommercialStockRequestFacade.CreateRequestCommand cmd = invocation.getArgument(0);
                    return new CommercialStockRequestFacade.CommercialStockRequestView(
                            1L, "REQ-1", 1L, cmd.commercialUsername(), StockActivityType.CREDIT, null,
                            com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus.CREATED,
                            null, null, null, null, 0, 0, cmd.note(), null, null, null, List.of());
                });
        when(linkRepository.save(any(StockRequestOrderLink.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(linkRepository.existsUnifiedLinkForOrder(any())).thenReturn(false);

        List<CommercialStockRequestFacade.CommercialStockRequestView> created =
                service.createFromPending(OrderSource.CUSTOMER_SPACE, true);

        assertEquals(1, created.size());
        assertEquals("commercial.a", created.get(0).commercialUsername());
    }

    @Test
    void createFromPending_rejectsWhenNothingEligible() {
        User staff = staffUser();
        when(userService.getCurrentUser()).thenReturn(staff);
        when(orderRepository.findEligiblePendingForStockRequest(any(), any(), any(), any()))
                .thenReturn(List.of());

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.createFromPending(null, false));
        assertTrue(ex.getMessage().contains("Aucune commande en attente"));
        verify(commercialStockRequestFacade, never()).createRequest(any());
    }

    @Test
    void previewPending_sumsQuantitiesPerCommercial() {
        User staff = staffUser();
        when(userService.getCurrentUser()).thenReturn(staff);
        Order order1 = order(10L, OrderStatus.PENDING, "commercial.a", item(article(1L), 2));
        Order order2 = order(11L, OrderStatus.PENDING, "commercial.a", item(article(1L), 3));
        when(orderRepository.findEligiblePendingForStockRequest(any(), any(), eq(""), any()))
                .thenReturn(List.of(order1, order2));

        PendingOrderStockPreviewDto preview = service.previewPending(null);

        assertEquals(2, preview.getOrderCount());
        assertEquals(1, preview.getGroups().size());
        assertEquals(5, preview.getGroups().get(0).getArticles().get(0).getQuantity());
    }

    private User staffUser() {
        User user = mock(User.class);
        UserPermission permission = mock(UserPermission.class);
        when(permission.getName()).thenReturn(UserPermissionConstant.ORDER_STOCK_REQUEST);
        when(user.getPermissions()).thenReturn(Set.of(permission));
        return user;
    }

    private Articles article(Long id) {
        Articles article = new Articles();
        article.setId(id);
        article.setName("Art-" + id);
        article.setCreditSalePrice(1000.0);
        article.setPurchasePrice(500.0);
        return article;
    }

    private OrderItem item(Articles article, int quantity) {
        OrderItem item = new OrderItem();
        item.setArticle(article);
        item.setQuantity(quantity);
        item.setUnitPrice(article.getCreditSalePrice());
        return item;
    }

    private Order order(Long id, OrderStatus status, String collector, OrderItem... items) {
        Order order = new Order();
        order.setId(id);
        order.setStatus(status);
        Client client = new Client();
        client.setId(id);
        client.setCollector(collector);
        order.setClient(client);
        Set<OrderItem> set = new HashSet<>();
        for (OrderItem item : items) {
            item.setOrder(order);
            set.add(item);
        }
        order.setItems(set);
        return order;
    }
}
