package com.optimize.elykia.tontine.api;

/**
 * SPI port : client final authentifié de l'espace client, pour lier les écrans libre-service tontine
 * (relevé, demande d'adhésion) au client connecté et jamais à un identifiant fourni par la requête.
 * Implémenté par le module {@code customer}.
 */
public interface TontineSelfServiceClientPort {

    /** Identifiant du client connecté ; lève une exception si l'utilisateur n'est pas un client final. */
    Long currentClientId();
}
