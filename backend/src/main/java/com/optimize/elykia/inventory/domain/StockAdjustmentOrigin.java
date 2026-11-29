package com.optimize.elykia.inventory.domain;

public enum StockAdjustmentOrigin {
    MANUAL,
    STOCK_COUNT,
    TRANSFER,
    RETURN,
    /** Mise au rebut de marchandise retournée placée en quarantaine : l'approbation sort la quarantaine. */
    RETURN_QUARANTINE,
    /** Manquant sur retour imputé au commercial : aucune marchandise n'est entrée au magasin. */
    RETURN_MISSING
}
