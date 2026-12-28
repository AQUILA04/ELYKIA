package com.optimize.elykia.tontine.application.board;

/** Ligne de projection : un article d'une commande. */
public record BoardItemRow(Long deliveryId, String articleName, Integer quantity) {
}
