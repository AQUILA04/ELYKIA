package com.optimize.elykia.inventory.api;

import com.optimize.elykia.inventory.domain.Articles;

import java.math.BigDecimal;

/**
 * Prix de référence tontine d'un article. Implémenté par le module tontine, qui détient la grille.
 */
public interface PackTontineReferencePrice {

    BigDecimal unitPrice(Articles article, Long agencyId);
}
