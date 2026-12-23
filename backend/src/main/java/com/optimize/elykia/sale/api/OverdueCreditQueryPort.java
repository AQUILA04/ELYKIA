package com.optimize.elykia.sale.api;

import java.time.LocalDate;
import java.util.List;

/**
 * Port Modulith ({@code sale :: api}) exposant les crédits échus non soldés d'un client,
 * triés du plus ancien au plus récent ({@code expected_end_date ASC, id ASC}).
 */
public interface OverdueCreditQueryPort {

    /**
     * Retourne les ventes à crédit {@code INPROGRESS} du client dont {@code expected_end_date < today}
     * et dont le reste à payer est strictement positif.
     */
    List<OverdueCreditView> findOverdueCreditsForClient(Long clientId, LocalDate today);
}
