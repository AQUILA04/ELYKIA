package com.optimize.elykia.tontine.domain;

/**
 * États d'un membre de tontine sans ambiguïté (plan tontine_redesign §5.2 & §5.5).
 * <ul>
 *     <li>{@link #SESSION_INPROGRESS} : session ouverte, membre en cotisation ;</li>
 *     <li>{@link #PENDING} : session close, aucune commande saisie (« À commander ») ;</li>
 *     <li>{@link #ORDER_AWAITING} : commande saisie, en attente de validation ;</li>
 *     <li>{@link #VALIDATED} : commande validée, à préparer au magasin ;</li>
 *     <li>{@link #READY} : préparée par le magasinier, prête à être remise au client par le commercial ;</li>
 *     <li>{@link #DELIVERED} : marchandise remise au client ;</li>
 *     <li>{@link #SETTLED_NO_DELIVERY} : soldé sans livraison (part société retenue, solde net crédité au compte client).</li>
 * </ul>
 */
public enum TontineMemberDeliveryStatus {
    SESSION_INPROGRESS,
    PENDING,
    ORDER_AWAITING,
    VALIDATED,
    READY,
    DELIVERED,
    SETTLED_NO_DELIVERY;

    public boolean isAwaitingValidation() {
        return this == ORDER_AWAITING || this == PENDING;
    }

    public boolean isReadyOrValidated() {
        return this == VALIDATED || this == READY;
    }

    public boolean isTerminal() {
        return this == DELIVERED || this == SETTLED_NO_DELIVERY;
    }
}
