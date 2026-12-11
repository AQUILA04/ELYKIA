package com.optimize.elykia.core.dto;

import com.optimize.elykia.core.entity.tontine.TontineDelivery;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record TontineDeliveryRespDto(Long id,
                                     TontineMemberRespDto tontineMember,
                                     LocalDateTime deliveryDate,
                                     LocalDateTime requestDate,
                                     Double totalAmount,
                                     Double remainingBalance,
                                     String commercialUsername,
                                     String reference,
                                     List<TontineDeliveryItemRespDto> items,
                                     String operationConsentCode,
                                     String syncConsentCode,
                                     String authenticityCode,
                                     LocalDate plannedDeliveryDate) {

    /** Sans date de livraison prévue (anciens appels). */
    public TontineDeliveryRespDto(Long id, TontineMemberRespDto tontineMember, LocalDateTime deliveryDate,
                                  LocalDateTime requestDate, Double totalAmount, Double remainingBalance,
                                  String commercialUsername, String reference, List<TontineDeliveryItemRespDto> items,
                                  String operationConsentCode, String syncConsentCode, String authenticityCode) {
        this(id, tontineMember, deliveryDate, requestDate, totalAmount, remainingBalance, commercialUsername,
                reference, items, operationConsentCode, syncConsentCode, authenticityCode, null);
    }

    /** Même livraison avec ses articles (la requête de liste des membres les laisse à null). */
    public TontineDeliveryRespDto withItems(List<TontineDeliveryItemRespDto> newItems) {
        return new TontineDeliveryRespDto(id, tontineMember, deliveryDate, requestDate, totalAmount, remainingBalance,
                commercialUsername, reference, newItems, operationConsentCode, syncConsentCode, authenticityCode,
                plannedDeliveryDate);
    }

    public static TontineDeliveryRespDto fromId(Long id) {
        if (id == null) {
            return null;
        }
        return new TontineDeliveryRespDto(id, null, null, null, null, null, null, null, null, null, null, null);
    }

    public static TontineDeliveryRespDto fromTontineDelivery(TontineDelivery delivery) {
        if (delivery == null) {
            return null;
        }
        return new TontineDeliveryRespDto(delivery.getId(),
                TontineMemberRespDto.fromId(delivery.getTontineMember().getId()),
                delivery.getDeliveryDate(),
                delivery.getRequestDate(),
                delivery.getTotalAmount(),
                delivery.getRemainingBalance(),
                delivery.getCommercialUsername(),
                delivery.getReference(),
                TontineDeliveryItemRespDto.fromDeliveryItems(delivery.getItems()),
                delivery.getOperationConsentCode(),
                delivery.getSyncConsentCode(),
                delivery.getAuthenticityCode(),
                delivery.getPlannedDeliveryDate());
    }
}
