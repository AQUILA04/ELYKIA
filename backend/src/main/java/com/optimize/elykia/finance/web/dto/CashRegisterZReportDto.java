package com.optimize.elykia.finance.web.dto;

import java.time.LocalDate;

/** Ticket Z d'une session de caisse : tiroir (espèces) et Mobile Money à part. */
public record CashRegisterZReportDto(
        Long sessionId,
        String cashier,
        LocalDate sessionDate,
        String status,
        double openingFloat,
        double cashAmount,
        double mobileMoneyAmount,
        double reversals,
        double expectedClosing,
        Double countedClosing,
        Double discrepancy,
        String closingNotes) {
}
