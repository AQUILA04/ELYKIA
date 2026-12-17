package com.optimize.elykia.finance.domain;

/** Points de préparation attestés à la main (plan year_end_closure §5.1). */
public enum FiscalYearCheckCode {
    TONTINE("La session tontine annuelle est terminée et les membres non livrés sont revus.", true, "/tontine/closure"),
    STOCK_INVENTORY("L'inventaire du dernier jour ouvré est fait, à l'entrepôt et chez chaque commercial.", true,
            "/stock/clotures"),
    CREDIT_BALANCES("Les avoirs des commerciaux sont imputés sur leurs dettes ouvertes.", true, "/finance/gaps"),
    CREDIT_REVIEW("Les crédits sans paiement depuis plus de 90 jours sont revus.", false, null),
    ORDERS("Les commandes en ligne et les demandes de stock en attente sont relues.", false, null),
    BANK_STATEMENTS("Les relevés bancaires de décembre sont demandés.", false, "/finance/treasury");

    private final String label;
    private final boolean blocking;
    private final String route;

    FiscalYearCheckCode(String label, boolean blocking, String route) {
        this.label = label;
        this.blocking = blocking;
        this.route = route;
    }

    public String label() {
        return label;
    }

    public boolean blocking() {
        return blocking;
    }

    public String route() {
        return route;
    }
}
