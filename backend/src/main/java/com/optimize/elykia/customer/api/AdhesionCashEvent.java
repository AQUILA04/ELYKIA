package com.optimize.elykia.customer.api;

import com.optimize.elykia.shared.domain.OperationType;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

@Getter
public class AdhesionCashEvent extends ApplicationEvent {
    private final String collector;
    private final double amount;
    private final OperationType operationType;
    private final String label;
    private final String description;
    /** Référence unique de l'encaissement : deux adhésions identiques restent deux lignes du registre. */
    private final String reference;

    public AdhesionCashEvent(
            Object source,
            String collector,
            double amount,
            OperationType operationType,
            String label,
            String description) {
        this(source, collector, amount, operationType, label, description, java.util.UUID.randomUUID().toString());
    }

    public AdhesionCashEvent(
            Object source,
            String collector,
            double amount,
            OperationType operationType,
            String label,
            String description,
            String reference) {
        super(source);
        this.reference = reference;
        this.collector = collector;
        this.amount = amount;
        this.operationType = operationType;
        this.label = label;
        this.description = description;
    }
}
