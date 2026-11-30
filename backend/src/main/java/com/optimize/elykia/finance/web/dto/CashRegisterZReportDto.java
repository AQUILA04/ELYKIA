package com.optimize.elykia.finance.web.dto;

import java.time.LocalDate;

/**
 * Ticket Z d'une session de caisse. Le tiroir ne contient que les espèces ; Flooz et Mixx by Yas sont rapprochés à part.
 * Les montants sont nets de remise ; {@code discountAmount} est l'indicateur « dont remises » (brut − net).
 */
public record CashRegisterZReportDto(
        Long sessionId,
        String cashier,
        LocalDate sessionDate,
        String status,
        double openingFloat,
        double cashAmount,
        double floozAmount,
        double mixxByYasAmount,
        double mobileMoneyAmount,
        double discountAmount,
        double reversals,
        double expectedClosing,
        Double countedClosing,
        Double discrepancy,
        String closingNotes) {
}
