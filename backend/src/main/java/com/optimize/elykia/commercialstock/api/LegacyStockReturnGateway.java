package com.optimize.elykia.commercialstock.api;

import java.util.Map;

/**
 * Passerelle vers les flux historiques des retours (crédit dans {@code sale}, tontine dans {@code tontine}).
 * Les retours unifiés sont des miroirs des retours v1 : l'écran de contrôle v2 valide et refuse par le flux
 * historique pour éviter un double mouvement de stock.
 */
public interface LegacyStockReturnGateway {

    StockActivityType activityType();

    /**
     * Valide le retour v1 : le stock du commercial diminue de la quantité déclarée, et seules les quantités
     * indiquées par article entrent au magasin (le manquant n'entre pas).
     */
    void validate(Long legacyReturnId, Map<Long, Integer> warehouseQuantities);

    void refuse(Long legacyReturnId);
}
