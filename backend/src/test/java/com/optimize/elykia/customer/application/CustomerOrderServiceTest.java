package com.optimize.elykia.customer.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.sale.domain.Order;
import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
import com.optimize.elykia.sale.infrastructure.persistence.OrderStatusHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomerOrderServiceTest {

    private final CustomerContextService context = mock(CustomerContextService.class);
    private final OrderRepository orders = mock(OrderRepository.class);
    private final CustomerOrderService service = new CustomerOrderService(
            context, mock(CustomerOnboardingService.class), orders, mock(OrderStatusHistoryRepository.class));

    @BeforeEach
    void connect() {
        Client me = client(1L);
        when(context.currentUsername()).thenReturn("moi");
        when(context.requireClient("moi")).thenReturn(me);
    }

    @Test
    void shouldReturnOwnOrder() {
        Order order = order(client(1L));
        when(orders.findById(7L)).thenReturn(Optional.of(order));

        assertThat(service.detail(7L).getReference()).isEqualTo("CMD-7");
        assertThat(service.detail(7L).getStatus()).isEqualTo("PENDING");
    }

    @Test
    void shouldHideAnotherClientsOrder() {
        Order order = order(client(2L));
        when(orders.findById(7L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.detail(7L))
                .isInstanceOf(CustomValidationException.class)
                .hasMessage("Commande introuvable.");
    }

    private static Client client(Long id) {
        Client client = mock(Client.class);
        when(client.getId()).thenReturn(id);
        return client;
    }

    private static Order order(Client owner) {
        Order order = new Order();
        order.setId(7L);
        order.setClient(owner);
        order.setStatus(OrderStatus.PENDING);
        order.setTotalAmount(3400.0);
        order.setOrderDate(LocalDateTime.of(2027, 1, 1, 10, 0));
        return order;
    }
}
