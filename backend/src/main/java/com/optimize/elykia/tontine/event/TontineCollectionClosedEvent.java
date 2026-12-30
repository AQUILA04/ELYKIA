package com.optimize.elykia.tontine.event;

/** La collecte d'une session vient d'être clôturée : les commandes de pack sont à créer (CH-13 A). */
public record TontineCollectionClosedEvent(Long sessionId) {
}
