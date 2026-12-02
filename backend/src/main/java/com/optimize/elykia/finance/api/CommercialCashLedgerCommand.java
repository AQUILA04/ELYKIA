package com.optimize.elykia.finance.api;

import com.optimize.elykia.finance.domain.CommercialCashCategory;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Écriture du registre « à verser », appelée dans la transaction de la pièce source.
 * {@code signedAmount} est négatif pour une annulation. La clé d'idempotence empêche un rejeu.
 */
public record CommercialCashLedgerCommand(
        Long agencyId,
        String commercialUsername,
        LocalDate businessDate,
        CommercialCashCategory category,
        BigDecimal signedAmount,
        String sourceType,
        String sourceId,
        String idempotencyKey,
        String recordedBy
) {
}
