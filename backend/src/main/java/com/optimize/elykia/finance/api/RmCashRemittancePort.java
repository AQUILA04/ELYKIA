package com.optimize.elykia.finance.api;

/**
 * Réception en caisse d'un bordereau de remise du Chef de recouvrement.
 * L'appelant reste dans sa transaction : un échec d'écriture annule la validation.
 */
public interface RmCashRemittancePort {

    void receive(RmCashRemittanceCommand command);
}
