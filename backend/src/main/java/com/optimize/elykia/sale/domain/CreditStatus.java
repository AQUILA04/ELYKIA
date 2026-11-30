package com.optimize.elykia.sale.domain;

public enum CreditStatus {
    CREATED,
    VALIDATED,
    INPROGRESS,
    DELIVERED,
    ENDED,
    SETTLED,
    /**
     * Crédit absorbé par une fusion (constitution de l'ancien stock commercial par crédits de type commercial).
     *
     * @deprecated la fusion de crédits est supprimée ; la valeur reste lisible pour l'historique
     * jusqu'au nettoyage après la mise en production.
     */
    @Deprecated(since = "2.26.0", forRemoval = true)
    MERGED,
    CANCELLED
}
