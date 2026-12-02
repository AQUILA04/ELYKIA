package com.optimize.elykia.finance.api;

import java.time.LocalDate;
import java.util.List;

/**
 * Arrêt des caisses au moment de la clôture des ventes.
 * Le module vente appelle ce port ; la finance ne dépend pas des ventes.
 */
public interface AgencyDayClosePort {

    List<AgencyDayCheck> checks(Long agencyId, LocalDate businessDate);

    void closeWithSale(Long agencyId, LocalDate businessDate, String waiverNote, String actor);

    void reopenFromSale(Long agencyId, LocalDate businessDate, String reason, String actor);
}
