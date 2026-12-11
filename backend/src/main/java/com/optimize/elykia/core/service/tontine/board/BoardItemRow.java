package com.optimize.elykia.core.service.tontine.board;

/** Ligne de projection : un article d'une commande. */
public record BoardItemRow(Long deliveryId, String articleName, Integer quantity) {
}
