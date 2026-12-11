package com.optimize.elykia.core.service.tontine.board;

import com.optimize.elykia.core.enumaration.StockRequestStatus;

import java.time.LocalDate;

/** Ligne de projection : une commande reprise dans une demande de sortie active. */
public record BoardLinkRow(
        Long deliveryId,
        Long requestId,
        String requestReference,
        StockRequestStatus requestStatus,
        String requestCollector,
        LocalDate requestDate,
        LocalDate requestDeliveryDate) {
}
