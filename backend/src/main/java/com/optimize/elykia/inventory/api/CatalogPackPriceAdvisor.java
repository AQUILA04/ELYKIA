package com.optimize.elykia.inventory.api;

import java.math.BigDecimal;

/** Prix tontine d'un article, pour avertir dès le catalogue que deux variantes d'un poste diffèrent. */
public interface CatalogPackPriceAdvisor {

    BigDecimal tontineUnitPrice(Long articleId);
}
