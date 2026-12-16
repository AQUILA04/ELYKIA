package com.optimize.elykia.core.service.store;

/**
 * Origine d'une réservation de stock magasin. Le compteur de l'article reste la quantité réservée.
 */
public record WarehouseReservationSource(
        String sourceType,
        Long sourceId,
        String reference,
        String commercial,
        String clientName,
        String clientType) {
}
