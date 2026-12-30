package com.optimize.elykia.tontine.web.dto.board;

import com.optimize.elykia.tontine.application.board.TontineDeliveryBoardStage;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Carte d'un membre dans le board de pilotage des livraisons. */
public record TontineDeliveryBoardMemberDto(
        Long memberId,
        Long clientId,
        String clientCode,
        String clientName,
        String phone,
        String quarter,
        String commercial,
        TontineDeliveryBoardStage stage,
        /** Livraison directe (remise sans demande de sortie). */
        boolean direct,
        /** Panier de la commande ; pour un membre sans commande, son solde disponible. */
        double amount,
        double availableContribution,
        double societyShare,
        LocalDate plannedDeliveryDate,
        LocalDateTime deliveryDate,
        String deliveryReference,
        /** Référence de la demande de sortie la plus avancée. */
        String requestReference,
        String requestStatus,
        /** Jours écoulés depuis la sortie du magasin, pour l'étape « chez le commercial ». */
        Integer daysWithCommercial,
        String packName) {
}
