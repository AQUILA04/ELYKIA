package com.optimize.elykia.client.api;

import com.optimize.common.securities.models.User;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;

/**
 * Garde d'écriture terrain : un commercial {@code PROMOTER} n'opère que s'il est
 * {@code ACTIVE} sur l'activité du dossier. Le staff (secrétaire, gestionnaire, admin)
 * n'est pas borné par cette affectation.
 */
public final class CommercialWriteAccess {

    private CommercialWriteAccess() {
    }

    public static void assertPromoterMayOperate(
            User user,
            Long clientId,
            PortfolioActivityType activityType,
            CommercialPortfolioAccessPort portfolioAccessPort) {
        if (user == null || clientId == null || activityType == null) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Opération refusée : commercial, client ou activité manquant.");
        }
        if (!CollectorAudienceSecurity.isPromoterOnly(user)) {
            return;
        }
        if (portfolioAccessPort == null) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Contrôle du portefeuille commercial indisponible.");
        }
        portfolioAccessPort.assertCommercialCanOperateOnClient(user.getUsername(), clientId, activityType);
    }
}
