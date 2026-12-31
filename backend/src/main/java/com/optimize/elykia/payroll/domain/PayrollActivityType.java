package com.optimize.elykia.payroll.domain;

public enum PayrollActivityType {
    CREDIT_RECOVERY,
    /** Recouvrement par le chef d'un crédit dont l'échéance est dépassée. */
    RM_LATE_RECOVERY,
    TONTINE_COLLECTION,
    CASH_SALE,
    CREDIT_SALE,
    /** Part du commercial sur un encaissement fait par le chef de recouvrement chez son client. */
    RM_SHARED_RECOVERY,
    /** Cotisation tontine payée par le client depuis l'application. */
    TONTINE_ONLINE,
    /** Carnet vendu : droit d'adhésion tontine encaissé. */
    MEMBERSHIP_FEE,
    FIXED_BONUS
}
