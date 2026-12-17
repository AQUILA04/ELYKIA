package com.optimize.elykia.core.event;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDate;

/**
 * Remise tontine annulée. Le rapport du jour de la remise perd une livraison
 * et une ligne de journal en négatif. Les recouvrements de la vente partent
 * par {@link CreditCollectionCancelledEvent}.
 */
@Getter
public class TontineDeliveryCancelledEvent extends ApplicationEvent {
    private final Double amount;
    private final String collector;
    private final String clientName;
    private final String reference;
    private final String reason;
    private final LocalDate operationDate;

    public TontineDeliveryCancelledEvent(Object source, Double amount, String collector, String clientName,
                                         String reference, String reason, LocalDate operationDate) {
        super(source);
        this.amount = amount;
        this.collector = collector;
        this.clientName = clientName;
        this.reference = reference;
        this.reason = reason;
        this.operationDate = operationDate != null ? operationDate : LocalDate.now();
    }
}
