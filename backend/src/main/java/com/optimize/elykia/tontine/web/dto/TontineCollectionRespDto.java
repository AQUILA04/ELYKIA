package com.optimize.elykia.tontine.web.dto;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.elykia.tontine.domain.TontineCollection;
import org.springframework.data.domain.Page;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record TontineCollectionRespDto(Long id, TontineMemberRespDto tontineMember, Double amount,
                                       LocalDateTime collectionDate, String commercialUsername,
                                       Boolean isDeliveryCollection, String reference,
                                       String operationConsentCode, Double confirmedAmount, String syncConsentCode,
                                       Double societyShareAmount, Boolean advanceToNextMonth, LocalDate contributionMonth) {


    public TontineCollectionRespDto(Long id, Long tontineMemberId, Double amount,
                                    LocalDateTime collectionDate, String commercialUsername,
                                    Boolean isDeliveryCollection, String reference,
                                    String operationConsentCode, Double confirmedAmount, String syncConsentCode,
                                    Double societyShareAmount, Boolean advanceToNextMonth, LocalDate contributionMonth) {
        this(id, TontineMemberRespDto.fromId(tontineMemberId), amount, collectionDate, commercialUsername, isDeliveryCollection,
                reference, operationConsentCode, confirmedAmount, syncConsentCode,
                societyShareAmount, advanceToNextMonth, contributionMonth);
    }

    public static TontineCollectionRespDto fromId(Long id) {
        if (id == null) {
            return null;
        }
        return new TontineCollectionRespDto(id, TontineMemberRespDto.fromId(0L), null, null, null,
                null, null, null, null, null, null, null, null);
    }

    public static TontineCollectionRespDto fromTontineCollection(TontineCollection tontineCollection) {
        if (tontineCollection == null) {
            return null;
        }
        return new TontineCollectionRespDto(tontineCollection.getId(),
                TontineMemberRespDto.fromId(tontineCollection.getTontineMember().getId()),
                TontineMoney.toNullableDouble(tontineCollection.getAmount()),
                tontineCollection.getCollectionDate(),
                tontineCollection.getCommercialUsername(),
                tontineCollection.getIsDeliveryCollection(),
                tontineCollection.getReference(),
                tontineCollection.getOperationConsentCode(),
                TontineMoney.toNullableDouble(tontineCollection.getConfirmedAmount()),
                tontineCollection.getSyncConsentCode(),
                TontineMoney.toNullableDouble(tontineCollection.getSocietyShareAmount()),
                tontineCollection.getAdvanceToNextMonth(),
                tontineCollection.getContributionMonth());
    }

    public static List<TontineCollectionRespDto> fromList(List<TontineCollection> tontineCollections) {
        if (tontineCollections == null) {
            return null;
        }
        return tontineCollections.stream().map(TontineCollectionRespDto::fromTontineCollection).toList();
    }

    public static Page<TontineCollectionRespDto> fromPage(Page<TontineCollection> tontineCollections) {
        if (tontineCollections == null) {
            return null;
        }
        return tontineCollections.map(TontineCollectionRespDto::fromTontineCollection);
    }
}
