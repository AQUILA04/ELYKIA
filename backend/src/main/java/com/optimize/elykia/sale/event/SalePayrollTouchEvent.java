package com.optimize.elykia.sale.event;

import org.springframework.context.ApplicationEvent;

import java.time.LocalDate;

/**
 * Une vente validée, démarrée ou annulée doit recalculer le gain du jour
 * à partir des pièces, sans volumes saisis.
 */
public class SalePayrollTouchEvent extends ApplicationEvent {

    private final String commercialUsername;
    private final LocalDate businessDate;
    private final String reference;

    public SalePayrollTouchEvent(Object source, String commercialUsername, LocalDate businessDate, String reference) {
        super(source);
        this.commercialUsername = commercialUsername;
        this.businessDate = businessDate;
        this.reference = reference;
    }

    public String getCommercialUsername() {
        return commercialUsername;
    }

    public LocalDate getBusinessDate() {
        return businessDate;
    }

    public String getReference() {
        return reference;
    }
}
