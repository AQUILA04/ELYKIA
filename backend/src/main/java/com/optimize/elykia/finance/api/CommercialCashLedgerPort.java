package com.optimize.elykia.finance.api;

/**
 * Registre « à verser ». L'appelant (vente, tontine, adhésion, carnet) reste dans sa transaction :
 * un échec d'écriture annule la pièce source.
 */
public interface CommercialCashLedgerPort {

    void record(CommercialCashLedgerCommand command);

    /** Vrai si cette clé a déjà une ligne au registre. Une extourne ne s'écrit que si l'entrée d'origine existe. */
    boolean exists(String idempotencyKey);
}
