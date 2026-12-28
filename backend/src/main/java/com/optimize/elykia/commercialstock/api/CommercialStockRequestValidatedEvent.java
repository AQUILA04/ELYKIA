package com.optimize.elykia.commercialstock.api;

/**
 * Publié après validation d'une demande unifiée. Les commandes crédit et les
 * livraisons tontine liées passent alors à l'étape suivante.
 */
public record CommercialStockRequestValidatedEvent(
        Long requestId,
        StockActivityType activityType) {
}
