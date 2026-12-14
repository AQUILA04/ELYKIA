package com.optimize.elykia.client.api;

/**
 * Vérifie qu'un quartier saisi existe dans le référentiel des localités,
 * sans créer de cycle Modulith vers le module organization.
 */
public interface ClientFieldReferencePort {

    boolean localityExists(String name);
}
