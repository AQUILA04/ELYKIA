package com.optimize.elykia.core.service.tontine.board;

import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Ligne de projection : un membre de la session, avec sa commande éventuelle. */
public record BoardMemberRow(
        Long memberId,
        Long clientId,
        String clientCode,
        String firstname,
        String lastname,
        String phone,
        String quarter,
        String commercial,
        TontineMemberDeliveryStatus deliveryStatus,
        Double availableContribution,
        Double societyShare,
        Long deliveryId,
        Double deliveryAmount,
        LocalDate plannedDeliveryDate,
        LocalDateTime deliveryDate,
        String deliveryReference) {
}
