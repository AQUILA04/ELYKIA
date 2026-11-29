package com.optimize.elykia.commercialstock.api;

public enum CommercialStockReturnStatus {
    CREATED,
    /** Contrôlé au magasin (ventilation bon / abîmé / périmé / manquant), en attente de validation. */
    INSPECTED,
    VALIDATED,
    RECEIVED,
    CANCELLED,
    REFUSED
}
