package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;

/** Vente à crédit en cours dont la fin prévue tombe dans la période (fonctionnalité « Échéances »). */
public record SaleClosingItemView(
        Long id,
        String reference,
        String clientName,
        String commercial,
        LocalDate expectedEnd,
        double dailyStake,
        double remaining) {
}
