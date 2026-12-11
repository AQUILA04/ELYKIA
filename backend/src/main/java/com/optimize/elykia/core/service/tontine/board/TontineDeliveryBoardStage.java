package com.optimize.elykia.core.service.tontine.board;

import com.optimize.elykia.core.enumaration.StockRequestStatus;

import java.util.Collection;

/**
 * Étape de livraison d'un membre de tontine après la clôture de la session.
 * Un membre est rangé à l'étape la plus avancée qu'il a atteinte.
 */
public enum TontineDeliveryBoardStage {
    /** Pas de commande. Le statut membre PENDING ne suffit pas : à la clôture tous les membres le prennent. */
    NO_ORDER,
    /** Commande enregistrée, aucune demande de sortie de stock active. */
    ORDERED,
    /** Commande reprise dans une demande de sortie créée ou validée, pas encore sortie du magasin. */
    REQUESTED,
    /** Demande servie par le magasinier : la marchandise est chez le commercial, pas encore remise au membre. */
    WITH_COMMERCIAL,
    /** Commande remise au membre. */
    DELIVERED;

    /**
     * @param hasDelivery      le membre a une commande (ligne {@code tontine_delivery})
     * @param memberDelivered  le statut du membre est DELIVERED
     * @param activeRequests   statuts des demandes de sortie actives liées à la commande
     *                         (liens supprimés, demandes annulées ou refusées déjà exclus)
     */
    public static TontineDeliveryBoardStage classify(boolean hasDelivery,
                                                     boolean memberDelivered,
                                                     Collection<StockRequestStatus> activeRequests) {
        if (memberDelivered) {
            return DELIVERED;
        }
        if (!hasDelivery) {
            return NO_ORDER;
        }
        if (activeRequests == null || activeRequests.isEmpty()) {
            return ORDERED;
        }
        if (activeRequests.contains(StockRequestStatus.DELIVERED)) {
            return WITH_COMMERCIAL;
        }
        return REQUESTED;
    }

    /**
     * Livraison directe : remise sans demande de sortie, servie sur le stock que le commercial
     * avait déjà demandé pour ses clients.
     */
    public static boolean isDirect(boolean memberDelivered, Collection<StockRequestStatus> activeRequests) {
        return memberDelivered && (activeRequests == null || activeRequests.isEmpty());
    }
}
