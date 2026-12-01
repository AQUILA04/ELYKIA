package com.optimize.elykia.finance.api;

/**
 * Registre « à verser ». L'appelant (vente, tontine, adhésion, carnet) reste dans sa transaction :
 * un échec d'écriture annule la pièce source.
 */
public interface CommercialCashLedgerPort {

    void record(CommercialCashLedgerCommand command);
}
