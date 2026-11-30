package com.optimize.elykia.sale.domain;

/** Traitement d'un retour client après encaissement. Seul l'échange est permis (paramètre {@code SALE_CUSTOMER_EXCHANGE}). */
public enum SaleRefundMode {
    /** Article défectueux remplacé à l'identique ; aucun mouvement d'argent. */
    EXCHANGE,
    /** @deprecated pas d'avoir sur le crédit : la règle métier n'admet que l'échange. */
    @Deprecated(since = "2.26.0", forRemoval = true)
    CREDIT_NOTE,
    /** @deprecated pas de remboursement : la règle métier n'admet que l'échange. */
    @Deprecated(since = "2.26.0", forRemoval = true)
    CASH_REFUND
}
