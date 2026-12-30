package com.optimize.elykia.sale.api;

/**
 * Inscrit une vente refusée à la synchronisation dans l'historique affiché dans « À traiter &gt; Échecs ».
 */
public interface SaleSyncFailureRecorder {

    void record(Long agencyId, String commercial, String reference, String message, String path);
}
