package com.optimize.elykia.tontine.event;

import org.springframework.context.ApplicationEvent;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Encaissement ou reprise du droit d'entrée tontine, distinct de la cotisation et du frais crédit. */
public class TontineMembershipFeeCashEvent extends ApplicationEvent {

    private final String collector;
    private final BigDecimal amount;
    private final Long paymentId;
    private final LocalDate businessDate;
    private final boolean reversal;

    public TontineMembershipFeeCashEvent(
            Object source,
            String collector,
            BigDecimal amount,
            Long paymentId,
            LocalDate businessDate,
            boolean reversal) {
        super(source);
        this.collector = collector;
        this.amount = amount;
        this.paymentId = paymentId;
        this.businessDate = businessDate;
        this.reversal = reversal;
    }

    public String getCollector() {
        return collector;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public LocalDate getBusinessDate() {
        return businessDate;
    }

    public boolean isReversal() {
        return reversal;
    }
}
