package com.optimize.elykia.sale.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Vue en lecture seule d'un crédit échu non soldé pour un client.
 * Exposée via {@code sale :: api} afin que {@code tontine} n'accède pas aux dépôts de {@code sale}.
 */
public record OverdueCreditView(
        Long creditId,
        String reference,
        LocalDate expectedEndDate,
        BigDecimal totalAmountRemaining
) {}
