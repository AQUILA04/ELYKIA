package com.optimize.elykia.core.service.tontine.allocation;

/**
 * Plafond d'une commande : le plus grand du solde prévisionnel (déjà ramené au solde net connu)
 * et du solde net augmenté des compléments liés à cette commande qui ne sont pas encore dans le solde
 * (collecte pas encore arrivée sur le serveur).
 */
public final class TontineOrderCeiling {

    private TontineOrderCeiling() {
    }

    public static double effective(double projectedCeiling, double available, double alreadyLinkedTopUp,
                                   Double declaredTopUp) {
        double declared = declaredTopUp != null ? Math.max(0.0, declaredTopUp) : 0.0;
        double notYetInBalance = Math.max(0.0, declared - Math.max(0.0, alreadyLinkedTopUp));
        return Math.max(projectedCeiling, Math.max(0.0, available) + notYetInBalance);
    }
}
