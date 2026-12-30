package com.optimize.elykia.sale.application;

/**
 * Traces d'une commande vendue depuis le terrain : référence imprimée par le téléphone,
 * montant confirmé par le commercial et codes de consentement.
 */
public record OrderSaleTrace(
        String reference,
        Double confirmedAmount,
        String operationConsentCode,
        String syncConsentCode
) {
}
