package com.optimize.elykia.finance.domain;

public enum FiscalYearStatus {
    /** L'année n'a pas commencé. */
    UPCOMING,
    OPEN,
    /** Décembre. */
    PREPARING,
    /** Année terminée, pas encore close. */
    CLOSING,
    CLOSED
}
