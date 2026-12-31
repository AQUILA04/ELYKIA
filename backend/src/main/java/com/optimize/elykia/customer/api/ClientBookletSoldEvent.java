package com.optimize.elykia.customer.api;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDate;

/** Carnet vendu à un client à crédit : droit d'adhésion encaissé, attribué à son commercial du moment. */
@Getter
public class ClientBookletSoldEvent extends ApplicationEvent {
    private final String commercialUsername;
    private final LocalDate businessDate;

    public ClientBookletSoldEvent(Object source, String commercialUsername, LocalDate businessDate) {
        super(source);
        this.commercialUsername = commercialUsername;
        this.businessDate = businessDate;
    }
}
