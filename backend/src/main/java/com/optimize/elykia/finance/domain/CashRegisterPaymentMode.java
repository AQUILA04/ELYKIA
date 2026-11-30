package com.optimize.elykia.finance.domain;

/** Mode d'encaissement au comptoir. Seules les espèces alimentent le tiroir. */
public enum CashRegisterPaymentMode {
    CASH,
    FLOOZ,
    MIXX_BY_YAS,
    /**
     * Mode générique de la première vague, avant le choix de l'opérateur.
     *
     * @deprecated remplacé par {@link #FLOOZ} et {@link #MIXX_BY_YAS} ; conservé pour lire les lignes déjà saisies.
     */
    @Deprecated(since = "2.26.0", forRemoval = true)
    MOBILE_MONEY;

    /** Paiement électronique : référence de transaction obligatoire, hors tiroir. */
    @SuppressWarnings("removal")
    public boolean isElectronic() {
        return this == FLOOZ || this == MIXX_BY_YAS || this == MOBILE_MONEY;
    }
}
