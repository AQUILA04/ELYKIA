package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;

/**
 * Une date de livraison prévue se change seule tant que la commande est ouverte
 * et que le membre n'est pas encore livré.
 */
public final class TontinePlannedDateRules {

    private TontinePlannedDateRules() {
    }

    public static void assertEditable(TontineDeliveryOrderStatus orderStatus, TontineMemberDeliveryStatus memberStatus) {
        if (orderStatus == TontineDeliveryOrderStatus.CANCELLED) {
            throw new CustomValidationException("Une commande annulée ne peut plus changer de date de livraison.");
        }
        if (memberStatus == TontineMemberDeliveryStatus.DELIVERED) {
            throw new CustomValidationException("Une commande déjà livrée ne peut plus changer de date de livraison.");
        }
        if (memberStatus != TontineMemberDeliveryStatus.PENDING
                && memberStatus != TontineMemberDeliveryStatus.VALIDATED) {
            throw new CustomValidationException(
                    "Seule une commande en attente ou validée peut changer de date de livraison.");
        }
    }
}
