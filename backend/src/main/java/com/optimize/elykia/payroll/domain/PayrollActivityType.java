package com.optimize.elykia.payroll.domain;

public enum PayrollActivityType {
    CREDIT_RECOVERY,
    /** Recouvrement par le chef d'un crédit dont l'échéance est dépassée. */
    RM_LATE_RECOVERY,
    TONTINE_COLLECTION,
    CASH_SALE,
    CREDIT_SALE,
    FIXED_BONUS
}
