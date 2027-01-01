package com.optimize.elykia.customer.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.customer.web.dto.CustomerOrderViewDto;
import com.optimize.elykia.sale.domain.Order;
import com.optimize.elykia.sale.domain.OrderItem;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
import com.optimize.elykia.sale.infrastructure.persistence.OrderStatusHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/** Suivi par le client de ses commandes, avant qu'elles ne deviennent des achats à crédit. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CustomerOrderService {

    private static final int MAX_ORDERS = 100;

    private final CustomerContextService contextService;
    private final CustomerOnboardingService customerOnboardingService;
    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;

    public List<CustomerOrderViewDto> list() {
        Client client = requireOrderingClient();
        return orderRepository.findByClient_Id(client.getId(),
                        PageRequest.of(0, MAX_ORDERS, Sort.by(Sort.Direction.DESC, "orderDate", "id")))
                .stream()
                .map(order -> summary(order).build())
                .toList();
    }

    public CustomerOrderViewDto detail(Long orderId) {
        Client client = requireOrderingClient();
        // Même réponse pour une commande absente, supprimée ou d'un autre client.
        Order order = orderRepository.findById(orderId)
                .filter(o -> o.getClient().getId().equals(client.getId()) && !"DELETED".equals(String.valueOf(o.getState())))
                .orElseThrow(() -> new CustomValidationException("Commande introuvable."));
        return summary(order)
                .items(items(order).stream()
                        .map(item -> CustomerOrderViewDto.Item.builder()
                                .articleName(item.getArticle().getName())
                                .quantity(item.getQuantity())
                                .unitPrice(item.getUnitPrice())
                                .totalPrice(item.getUnitPrice() * item.getQuantity())
                                .build())
                        .toList())
                .history(historyRepository.findByOrder_IdOrderByChangeTimestampAscIdAsc(order.getId()).stream()
                        .map(step -> CustomerOrderViewDto.Step.builder()
                                .status(step.getNewStatus().name())
                                .at(step.getChangeTimestamp().toString())
                                .build())
                        .toList())
                .build();
    }

    private CustomerOrderViewDto.CustomerOrderViewDtoBuilder summary(Order order) {
        return CustomerOrderViewDto.builder()
                .id(String.valueOf(order.getId()))
                .reference("CMD-" + order.getId())
                .status(order.getStatus().name())
                .totalAmount(order.getTotalAmount())
                .createdAt(order.getOrderDate().toString())
                .articleCount(items(order).stream().mapToInt(OrderItem::getQuantity).sum());
    }

    private static Set<OrderItem> items(Order order) {
        return order.getItems() == null ? Set.of() : order.getItems();
    }

    /** Un compte en attente peut commander sous conditions : il doit aussi pouvoir suivre sa commande. */
    private Client requireOrderingClient() {
        Client client = contextService.requireClient(contextService.currentUsername());
        if (!client.isActivationPending()) {
            customerOnboardingService.assertPortalFeatureAllowed(client);
        }
        return client;
    }
}
