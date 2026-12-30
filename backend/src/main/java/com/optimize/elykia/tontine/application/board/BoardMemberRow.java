package com.optimize.elykia.tontine.application.board;

import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;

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
        String deliveryReference,
        String packName) {

    public BoardMemberRow(Long memberId, Long clientId, String clientCode, String firstname, String lastname,
                          String phone, String quarter, String commercial, TontineMemberDeliveryStatus deliveryStatus,
                          Double availableContribution, Double societyShare, Long deliveryId, Double deliveryAmount,
                          LocalDate plannedDeliveryDate, LocalDateTime deliveryDate, String deliveryReference) {
        this(memberId, clientId, clientCode, firstname, lastname, phone, quarter, commercial, deliveryStatus,
                availableContribution, societyShare, deliveryId, deliveryAmount, plannedDeliveryDate, deliveryDate,
                deliveryReference, null);
    }
}
