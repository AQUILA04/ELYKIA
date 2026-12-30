package com.optimize.elykia.tontine.domain;

/** Prise en charge, par le commercial, d'une inscription faite par le chef de recouvrement (V2-R1). */
public enum TontineAcknowledgementStatus {
    NOT_REQUIRED,
    PENDING,
    ACKNOWLEDGED,
    REJECTED
}
