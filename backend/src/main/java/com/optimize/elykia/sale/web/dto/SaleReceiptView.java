package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;
import java.util.List;

public record SaleReceiptView(
        boolean found,
        String message,
        String reference,
        String clientName,
        LocalDate date,
        String status,
        double amount,
        List<String> lines,
        String authenticityCode) {

    public static SaleReceiptView unknown() {
        return new SaleReceiptView(false, "Ce reçu ne provient pas d'Elykia.",
                null, null, null, null, 0.0, List.of(), null);
    }
}
