package com.optimize.elykia.core.enumaration;

public enum TontineStockMovementType {
    STOCK_IN,
    TONTINE_DELIVERY,
    /** Remise au membre annulée : les unités reviennent au stock tontine du commercial. */
    TONTINE_DELIVERY_CANCEL,
    RETURN
}
