package com.optimize.elykia.tontine.domain;

import com.optimize.elykia.client.entity.Client;
import org.springframework.util.StringUtils;

/**
 * Commercial de la commande et de la remise tontine.
 * Ordre : commercial déjà porté par la commande, puis commercial tontine du client,
 * puis commercial crédit seulement si les deux premiers sont vides.
 */
public final class TontineDeliveryCommercial {

    private TontineDeliveryCommercial() {
    }

    public static String of(TontineDelivery delivery) {
        if (delivery == null) {
            return null;
        }
        if (StringUtils.hasText(delivery.getCommercialUsername())) {
            return delivery.getCommercialUsername().trim();
        }
        Client client = delivery.getTontineMember() != null ? delivery.getTontineMember().getClient() : null;
        return of(client);
    }

    public static String of(Client client) {
        if (client == null) {
            return null;
        }
        if (StringUtils.hasText(client.getTontineCollector())) {
            return client.getTontineCollector().trim();
        }
        if (StringUtils.hasText(client.getCollector())) {
            return client.getCollector().trim();
        }
        return null;
    }

    public static String require(Client client) {
        String commercial = of(client);
        if (!StringUtils.hasText(commercial)) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Le client n'a pas de commercial tontine associé : impossible d'enregistrer la commande.");
        }
        return commercial;
    }
}
