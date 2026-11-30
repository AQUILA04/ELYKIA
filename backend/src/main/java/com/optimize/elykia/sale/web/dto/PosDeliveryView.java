package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;
import java.util.List;

/** Vente caisse payée, en attente de remise par le magasin. */
public record PosDeliveryView(
        Long saleId,
        String reference,
        String authenticityCode,
        String customerName,
        LocalDate saleDate,
        double amount,
        List<String> lines) {
}
