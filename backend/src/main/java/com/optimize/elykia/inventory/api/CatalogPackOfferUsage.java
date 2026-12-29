package com.optimize.elykia.inventory.api;

/**
 * Indique si un pack du catalogue est déjà lié à au moins une offre d'opération.
 * Implémenté par les modules d'offre (tontine aujourd'hui) pour éviter une dépendance inverse.
 */
public interface CatalogPackOfferUsage {

    boolean isUsed(Long catalogPackId);

    boolean isVersionUsed(Long catalogPackVersionId);

    long countOffers(Long catalogPackId);
}
