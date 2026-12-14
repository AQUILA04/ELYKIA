package com.optimize.elykia.client.api;

import java.util.List;

/**
 * Port SPI implémenté par les modules aval ({@code sale}, {@code tontine}, {@code client})
 * afin de déterminer sans cycle Spring Modulith si un client détient une opération en cours
 * (crédit non soldé, participation tontine non soldée, commande ouverte, solde de compte non nul — RG-33).
 */
public interface ClientOngoingOperationPort {

    /**
     * Retourne une liste vide si aucune opération en cours n'existe pour ce client dans le module implémentant ce port,
     * sinon les libellés métier expliquant la protection contre l'archivage.
     */
    List<String> describeOngoingOperations(Long clientId);

    default boolean hasOngoingOperations(Long clientId) {
        List<String> descriptions = describeOngoingOperations(clientId);
        return descriptions != null && !descriptions.isEmpty();
    }
}
