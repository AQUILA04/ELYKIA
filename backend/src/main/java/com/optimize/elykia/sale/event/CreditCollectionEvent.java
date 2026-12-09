package com.optimize.elykia.sale.event;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDate;

@Getter
public class CreditCollectionEvent extends ApplicationEvent {
    private final Double amount;
    private final String collector;
    private final String creditReference;
    private final String recoveryReference;
    private final Double reliquatGeneratedAmount;
    private final Double reliquatUsedAmount;
    /** Journée de caisse cible ; null = jour courant. */
    private final LocalDate operationDate;

    public CreditCollectionEvent(Object source, Double amount, String collector, String creditReference,
            String recoveryReference, Double reliquatGeneratedAmount, Double reliquatUsedAmount) {
        this(source, amount, collector, creditReference, recoveryReference,
                reliquatGeneratedAmount, reliquatUsedAmount, null);
    }

    public CreditCollectionEvent(Object source, Double amount, String collector, String creditReference,
            String recoveryReference, Double reliquatGeneratedAmount, Double reliquatUsedAmount,
            LocalDate operationDate) {
        super(source);
        this.amount = amount;
        this.collector = collector;
        this.creditReference = creditReference;
        this.recoveryReference = recoveryReference;
        this.reliquatGeneratedAmount = reliquatGeneratedAmount;
        this.reliquatUsedAmount = reliquatUsedAmount;
        this.operationDate = operationDate;
    }
}
