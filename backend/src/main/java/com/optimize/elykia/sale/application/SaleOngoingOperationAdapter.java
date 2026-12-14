package com.optimize.elykia.sale.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.api.ClientOngoingOperationPort;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.OrderStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Adaptateur SPI {@link ClientOngoingOperationPort} côté module Ventes :
 * détecte les crédits non soldés et les commandes ouvertes (RG-33).
 */
@Component
@RequiredArgsConstructor
public class SaleOngoingOperationAdapter implements ClientOngoingOperationPort {

    private static final List<CreditStatus> OPEN_CREDIT_STATUSES = List.of(
            CreditStatus.CREATED, CreditStatus.VALIDATED, CreditStatus.INPROGRESS, CreditStatus.DELIVERED);

    private static final List<OrderStatus> OPEN_ORDER_STATUSES = List.of(
            OrderStatus.PENDING, OrderStatus.ACCEPTED, OrderStatus.READY);

    private final CreditRepository creditRepository;
    private final OrderRepository orderRepository;

    @Override
    public List<String> describeOngoingOperations(Long clientId) {
        if (clientId == null) {
            return List.of();
        }
        List<String> ongoing = new ArrayList<>();
        Integer openCredits = creditRepository.countByClient_idAndStatusAndVisibility(
                clientId, OPEN_CREDIT_STATUSES, State.ENABLED);
        if (openCredits != null && openCredits > 0) {
            ongoing.add(openCredits + " crédit(s) non soldé(s)");
        }
        long openOrders = orderRepository.findByClient_Id(clientId, Pageable.unpaged())
                .stream()
                .filter(o -> !State.DELETED.equals(o.getState()) && OPEN_ORDER_STATUSES.contains(o.getStatus()))
                .count();
        if (openOrders > 0) {
            ongoing.add(openOrders + " commande(s) en cours");
        }
        return ongoing;
    }
}
