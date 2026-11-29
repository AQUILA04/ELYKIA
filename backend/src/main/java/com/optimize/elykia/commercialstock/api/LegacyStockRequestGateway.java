package com.optimize.elykia.commercialstock.api;

/**
 * Passerelle vers les anciennes demandes (crédit, tontine) dont la demande unifiée n'est qu'un miroir.
 * Le module {@code commercialstock} ne doit jamais valider ni livrer lui-même un miroir : le flux
 * historique fait les mouvements de stock puis resynchronise le miroir. Implémentée par les modules
 * {@code sale} (CREDIT) et {@code tontine} (TONTINE).
 */
public interface LegacyStockRequestGateway {

    StockActivityType activityType();

    /** Valide l'ancienne demande (réservation du stock de l'agence). */
    void validate(Long legacyRequestId);

    /** Livre l'ancienne demande ; la quantité sortie est plafonnée par la préparation éventuelle. */
    void deliver(Long legacyRequestId);
}
