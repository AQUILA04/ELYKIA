package com.optimize.elykia.sale.api;

import com.optimize.elykia.sale.web.dto.SaleDayCheckView;

import java.time.LocalDate;
import java.util.List;

/**
 * Port SPI permettant aux modules aval (notamment {@code tontine}) de contribuer des lignes de
 * contrôle à la clôture des ventes du jour sans créer de cycle Spring Modulith ({@code tontine -> sale}).
 */
public interface SaleDayClosureContributor {

    /**
     * Contrôles complémentaires pour une agence et une journée métier données.
     * Les avertissements tontine ne bloquent pas la clôture des ventes ({@code blocking = false}).
     */
    List<SaleDayCheckView> additionalChecks(Long agencyId, LocalDate businessDate);
}
