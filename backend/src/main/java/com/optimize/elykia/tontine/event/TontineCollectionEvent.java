package com.optimize.elykia.tontine.event;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDate;

@Getter
public class TontineCollectionEvent extends ApplicationEvent {
    private final Double amount;
    private final String collector;
    private final String clientName;
    /** Jour de cotisation (cotisationDate / collectionDate) — calcul membre et ventilation rattrapage. */
    private final LocalDate operationDate;
    /** Date de saisie / d'encaissement réel (receivedOn / date_reg) — registre Finance « à verser ». */
    private final LocalDate captureDate;
    private final LocalDate receivedOn;
    private final Long collectionId;
    private final String collectionReference;

    public TontineCollectionEvent(Object source, Double amount, String collector, String clientName,
            LocalDate operationDate, LocalDate captureDate) {
        this(source, amount, collector, clientName, operationDate, captureDate, null, null);
    }

    public TontineCollectionEvent(Object source, Double amount, String collector, String clientName,
            LocalDate operationDate, LocalDate captureDate, Long collectionId, String collectionReference) {
        this(source, amount, collector, clientName, operationDate, captureDate, captureDate, collectionId, collectionReference);
    }

    public TontineCollectionEvent(Object source, Double amount, String collector, String clientName,
            LocalDate operationDate, LocalDate captureDate, LocalDate receivedOn,
            Long collectionId, String collectionReference) {
        super(source);
        this.amount = amount;
        this.collector = collector;
        this.clientName = clientName;
        this.operationDate = operationDate != null ? operationDate : captureDate;
        this.captureDate = captureDate != null ? captureDate : this.operationDate;
        this.receivedOn = receivedOn != null ? receivedOn : this.captureDate;
        this.collectionId = collectionId;
        this.collectionReference = collectionReference;
    }

    public boolean isCatchup() {
        return operationDate != null && captureDate != null && !operationDate.equals(captureDate);
    }
}
