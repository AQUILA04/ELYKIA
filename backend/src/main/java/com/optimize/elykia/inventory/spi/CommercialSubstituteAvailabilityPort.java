package com.optimize.elykia.inventory.spi;

/**
 * Port SPI permettant au module {@code inventory} d'interroger la disponibilité terrain
 * d'un article substitut dans le stock commercial continu ({@code commercialstock})
 * sans créer de cycle Spring Modulith.
 */
public interface CommercialSubstituteAvailabilityPort {

    /**
     * Retourne la quantité disponible à la vente pour un commercial, un article et une activité
     * ({@code CREDIT} ou {@code TONTINE}).
     */
    int availableForSale(String commercialUsername, Long articleId, String activityType);
}
