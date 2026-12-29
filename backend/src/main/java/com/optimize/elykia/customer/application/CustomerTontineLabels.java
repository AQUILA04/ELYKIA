package com.optimize.elykia.customer.application;

import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontinePackProgressStatus;

/**
 * Libellés français exposés à l'espace client. Un code brut ({@code READY}) n'est jamais le texte d'écran.
 */
public final class CustomerTontineLabels {

    private CustomerTontineLabels() {
    }

    public static String deliveryStatus(TontineMemberDeliveryStatus status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case SESSION_INPROGRESS -> "Session active";
            case PENDING -> "En attente livraison";
            case ORDER_AWAITING -> "En attente de validation";
            case VALIDATED -> "Livraison validée";
            case READY -> "Prête";
            case DELIVERED -> "Livrée";
            case SETTLED_NO_DELIVERY -> "Soldée sans livraison";
        };
    }

    public static String packProgress(TontinePackProgressStatus status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case ON_TRACK -> "En bonne voie";
            case BEHIND -> "En retard";
            case PACK_REACHED -> "Pack atteint";
        };
    }
}
