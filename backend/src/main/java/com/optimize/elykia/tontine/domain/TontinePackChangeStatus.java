package com.optimize.elykia.tontine.domain;

public enum TontinePackChangeStatus {
    APPLIED,
    PENDING_APPROVAL,
    /** Montée de pack acceptée, en attente du versement de la période écoulée. */
    PENDING_REGULARIZATION,
    REJECTED
}
