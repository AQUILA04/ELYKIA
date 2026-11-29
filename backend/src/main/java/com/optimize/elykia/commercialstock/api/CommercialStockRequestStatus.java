package com.optimize.elykia.commercialstock.api;

public enum CommercialStockRequestStatus {
    CREATED,
    VALIDATED,
    /** Préparée au magasin (quantités prélevées saisies), en attente de remise au commercial. */
    PREPARED,
    DELIVERED,
    CANCELLED,
    REFUSED
}
