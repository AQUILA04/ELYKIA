package com.optimize.elykia.tontine.web.dto;

import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineMoney;
import org.springframework.data.domain.Page;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Historique de collectes sans association JPA : le téléphone et la fiche membre
 * lisent des champs scalaires, pas un proxy de commande.
 */
public record TontineCollectionHistoryDto(
        Long id,
        Long tontineMemberId,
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
        LocalDate cotisationDate,
        LocalDate receivedOn,
        Long tontineDeliveryId,
        String deliveryClientReference
) {
    public static TontineCollectionHistoryDto from(TontineCollection collection) {
        if (collection == null) {
            return null;
        }
        Long memberId = collection.getTontineMember() == null ? null : collection.getTontineMember().getId();
        return new TontineCollectionHistoryDto(
                collection.getId(),
                memberId,
                TontineMoney.toNullableDouble(collection.getAmount()),
                collection.getCollectionDate(),
                collection.getCommercialUsername(),
                collection.getIsDeliveryCollection(),
                collection.getBalanceTopUp(),
                collection.getReference(),
                collection.getNotes(),
                collection.getOperationConsentCode(),
                TontineMoney.toNullableDouble(collection.getConfirmedAmount()),
                collection.getSyncConsentCode(),
                TontineMoney.toNullableDouble(collection.getSocietyShareAmount()),
                collection.getAdvanceToNextMonth(),
                collection.getContributionMonth(),
                collection.getCotisationDate(),
                collection.getReceivedOn(),
                collection.getTontineDeliveryId(),
                collection.getDeliveryClientReference());
    }

    public static Page<TontineCollectionHistoryDto> fromPage(Page<TontineCollection> page) {
        return page == null ? null : page.map(TontineCollectionHistoryDto::from);
    }
}
