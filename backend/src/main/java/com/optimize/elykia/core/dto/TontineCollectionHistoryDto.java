package com.optimize.elykia.core.dto;

import com.optimize.elykia.core.entity.tontine.TontineCollection;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import org.springframework.data.domain.Page;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Historique des collectes d'un membre. Uniquement des valeurs simples :
 * la commande liée est un identifiant, jamais l'entité (proxy lazy).
 */
public record TontineCollectionHistoryDto(
        Long id,
        MemberLink tontineMember,
        Double amount,
        LocalDateTime collectionDate,
        String commercialUsername,
        Boolean isDeliveryCollection,
        Boolean balanceTopUp,
        String reference,
        String notes,
        String operationConsentCode,
        Double confirmedAmount,
        String syncConsentCode,
        Double societyShareAmount,
        Boolean advanceToNextMonth,
        LocalDate contributionMonth,
        LocalDateTime operationDate,
        LocalDate accountingDate,
        String deliveryClientReference,
        Long deliveryId) {

    public record MemberLink(Long id) {
    }

    public static TontineCollectionHistoryDto from(TontineCollection collection) {
        if (collection == null) {
            return null;
        }
        TontineMember member = collection.getTontineMember();
        return new TontineCollectionHistoryDto(
                collection.getId(),
                member == null || member.getId() == null ? null : new MemberLink(member.getId()),
                collection.getAmount(),
                collection.getCollectionDate(),
                collection.getCommercialUsername(),
                collection.getIsDeliveryCollection(),
                collection.getBalanceTopUp(),
                collection.getReference(),
                collection.getNotes(),
                collection.getOperationConsentCode(),
                collection.getConfirmedAmount(),
                collection.getSyncConsentCode(),
                collection.getSocietyShareAmount(),
                collection.getAdvanceToNextMonth(),
                collection.getContributionMonth(),
                collection.getOperationDate(),
                collection.getAccountingDate(),
                collection.getDeliveryClientReference(),
                deliveryId(collection.getDelivery()));
    }

    public static Page<TontineCollectionHistoryDto> fromPage(Page<TontineCollection> page) {
        return page == null ? null : page.map(TontineCollectionHistoryDto::from);
    }

    /** L'identifiant est déjà dans le proxy : pas de chargement de la commande. */
    static Long deliveryId(TontineDelivery delivery) {
        return delivery == null ? null : delivery.getId();
    }
}
