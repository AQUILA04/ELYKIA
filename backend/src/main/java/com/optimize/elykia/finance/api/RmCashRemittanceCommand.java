package com.optimize.elykia.finance.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Montant réellement reçu au guichet, plus la ventilation par commercial et par jour
 * d'encaissement. Chaque part commerciale solde le « à verser » correspondant.
 */
public record RmCashRemittanceCommand(
        Long remittanceId,
        Long agencyId,
        String remittanceReference,
        LocalDate businessDate,
        BigDecimal receivedAmount,
        String receivedBy,
        List<CommercialShare> commercialShares
) {
    public record CommercialShare(
            String commercialUsername,
            LocalDate operationDate,
            BigDecimal amount
    ) {
    }
}
