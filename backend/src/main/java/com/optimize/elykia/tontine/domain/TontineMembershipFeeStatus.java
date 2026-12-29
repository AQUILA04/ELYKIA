package com.optimize.elykia.tontine.domain;

/** État du droit d'entrée porté par une demande ou un paiement. */
public enum TontineMembershipFeeStatus {
    NOT_REQUIRED,
    DUE,
    DECLARED,
    IN_PROGRESS,
    COLLECTED,
    FAILED,
    REFUND_DUE,
    REFUNDED,
    MANUAL_SETTLED
}
