package com.optimize.elykia.carnet.event;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDate;

@Getter
public class RecoveryManagerCollectionEvent extends ApplicationEvent {
    private final String commercialUsername;
    private final Double amount;
    private final LocalDate operationDate;

    public RecoveryManagerCollectionEvent(Object source, String commercialUsername, Double amount) {
        this(source, commercialUsername, amount, null);
    }

    public RecoveryManagerCollectionEvent(Object source, String commercialUsername, Double amount, LocalDate operationDate) {
        super(source);
        this.commercialUsername = commercialUsername;
        this.amount = amount;
        this.operationDate = operationDate;
    }
}
