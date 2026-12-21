package com.optimize.elykia.core.util;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import org.springframework.util.StringUtils;

/**
 * Commercial dont le stock tontine sert à la remise.
 * La commande porte déjà ce nom. Le commercial crédit du client n'est un repli
 * que si la commande et le commercial tontine sont vides.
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
        Client client = clientOf(delivery);
        if (client != null && StringUtils.hasText(client.getTontineCollector())) {
            return client.getTontineCollector().trim();
        }
        if (client != null && StringUtils.hasText(client.getCollector())) {
            return client.getCollector().trim();
        }
        return null;
    }

    public static String require(TontineDelivery delivery) {
        String commercial = of(delivery);
        if (!StringUtils.hasText(commercial)) {
            throw new CustomValidationException(
                    "Le client n'a pas de commercial tontine associé : impossible de remettre la commande.");
        }
        return commercial;
    }

    private static Client clientOf(TontineDelivery delivery) {
        TontineMember member = delivery.getTontineMember();
        return member != null ? member.getClient() : null;
    }
}
