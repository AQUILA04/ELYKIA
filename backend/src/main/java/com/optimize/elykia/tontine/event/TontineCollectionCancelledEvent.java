package com.optimize.elykia.tontine.event;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDate;

@Getter
public class TontineCollectionCancelledEvent extends ApplicationEvent {
    private final Double amount;
    private final String collector;
    private final String clientName;
    private final String reference;
    private final Long collectionId;
    /** Jour de cotisation (cotisationDate / collectionDate). */
    private final LocalDate operationDate;
    /** Date de saisie (date_reg). */
    private final LocalDate captureDate;
    /** Jour réel d'encaissement (receivedOn) — contre-passation registre Finance. */
    private final LocalDate receivedOn;

    public TontineCollectionCancelledEvent(Object source, Double amount, String collector, String clientName,
            String reference, LocalDate operationDate, LocalDate captureDate) {
        this(source, amount, collector, clientName, reference, null, operationDate, captureDate);
    }

    public TontineCollectionCancelledEvent(Object source, Double amount, String collector, String clientName,
            String reference, Long collectionId, LocalDate operationDate, LocalDate captureDate) {
        this(source, amount, collector, clientName, reference, collectionId, operationDate, captureDate, captureDate);
    }

    public TontineCollectionCancelledEvent(Object source, Double amount, String collector, String clientName,
            String reference, Long collectionId, LocalDate operationDate, LocalDate captureDate, LocalDate receivedOn) {
        super(source);
        this.amount = amount;
        this.collector = collector;
        this.clientName = clientName;
        this.reference = reference;
        this.collectionId = collectionId;
        this.operationDate = operationDate != null ? operationDate : captureDate;
        this.captureDate = captureDate != null ? captureDate : this.operationDate;
        this.receivedOn = receivedOn != null ? receivedOn : this.captureDate;
    }
}
