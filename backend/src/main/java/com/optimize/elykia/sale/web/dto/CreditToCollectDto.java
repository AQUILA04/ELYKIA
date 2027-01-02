package com.optimize.elykia.sale.web.dto;

/** Ligne de l'écran « Saisir des encaissements ». */
public record CreditToCollectDto(
        Long creditId,
        String reference,
        Long clientId,
        String clientName,
        String quarter,
        Double dailyStake,
        Double remaining,
        Double reliquat) {
}
