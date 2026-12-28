package com.optimize.elykia.tontine.application.board;

import com.optimize.elykia.sale.domain.StockRequestStatus;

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
