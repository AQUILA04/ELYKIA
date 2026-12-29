package com.optimize.elykia.client.api;

import com.optimize.common.securities.models.User;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;

/**
 * Garde d'écriture terrain : un commercial {@code PROMOTER} n'opère que s'il est
 * {@code ACTIVE} sur l'activité du dossier. Le staff (secrétaire, gestionnaire, admin)
 * n'est pas borné par cette affectation. Un appel sans utilisateur courant (flux
 * interne, lot, alignement) n'est pas une session promoteur : le contrôle HTTP
 * d'authentification reste en amont.
 */
public final class CommercialWriteAccess {

    private CommercialWriteAccess() {
    }

    public static void assertPromoterMayOperate(
            User user,
            Long clientId,
            PortfolioActivityType activityType,
            CommercialPortfolioAccessPort portfolioAccessPort) {
        if (!CollectorAudienceSecurity.isPromoterOnly(user)) {
            return;
        }
        if (clientId == null || activityType == null) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Opération refusée : client ou activité manquant pour le commercial.");
        }
        if (portfolioAccessPort == null) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Contrôle du portefeuille commercial indisponible.");
        }
        portfolioAccessPort.assertCommercialCanOperateOnClient(user.getUsername(), clientId, activityType);
    }
}
