package com.optimize.elykia.core.dto;

import com.optimize.elykia.client.dto.ClientRespDto;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineMemberFrequency;
import com.optimize.elykia.core.enumaration.TontineMemberRegistrationSource;
import com.optimize.elykia.core.enumaration.TontineSocietyShareStatus;
import org.springframework.data.domain.Page;

import java.time.LocalDateTime;
import java.util.Objects;

public record TontineMemberRespDto(Long id, TontineSession tontineSession, ClientRespDto client,
                                   Double totalContribution,
                                   TontineMemberDeliveryStatus deliveryStatus,
                                   LocalDateTime registrationDate,
                                   TontineDeliveryRespDto delivery,
                                   TontineMemberFrequency frequency,
                                   Double amount,
                                   String notes,
                                   Double societyShare,
                                   Double availableContribution,
                                   Integer validatedMonths,
                                   Integer currentMonthDays,
                                   String operationConsentCode,
                                   String syncConsentCode,
                                   Double totalDeliveryCollections,
                                   Boolean carnetVerified,
                                   LocalDateTime carnetVerifiedAt,
                                   String carnetVerifiedBy,
                                   TontineMemberRegistrationSource registrationSource,
                                   Boolean selfRegistered,
                                   Boolean fieldControlled,
                                   Double projectedBalance,
                                   Double societyShareOverride,
                                   TontineSocietyShareStatus societyShareStatus,
                                   Boolean societyShareLocked,
                                   Double societyShareComputed
                                   ) {

    public static TontineMemberRespDto fromId(Long id) {
        if (Objects.isNull(id)) {
            return null;
        }

        return new TontineMemberRespDto(id, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public static TontineMemberRespDto fromTontineMember(TontineMember member) {
        if (Objects.isNull(member)) {
            return null;
        }
        TontineMemberRegistrationSource source = member.getRegistrationSource() != null
                ? member.getRegistrationSource()
                : TontineMemberRegistrationSource.STAFF;
        return new TontineMemberRespDto(member.getId(), member.getTontineSession(), ClientRespDto.fromClient(member.getClient()),
                member.getTotalContribution(), member.getDeliveryStatus(), member.getRegistrationDate(), TontineDeliveryRespDto.fromTontineDelivery(member.getDelivery()), member.getFrequency(),
                member.getAmount(), member.getNotes(), member.getSocietyShare(), member.getAvailableContribution(),
                member.getValidatedMonths(), member.getCurrentMonthDays(), member.getOperationConsentCode(), member.getSyncConsentCode(),
                member.getTotalDeliveryCollections(),
                Boolean.TRUE.equals(member.getCarnetVerified()),
                member.getCarnetVerifiedAt(),
                member.getCarnetVerifiedBy(),
                source,
                source == TontineMemberRegistrationSource.CUSTOMER_SPACE,
                null,
                null,
                member.getSocietyShareOverride(),
                member.getSocietyShareStatus() != null ? member.getSocietyShareStatus() : TontineSocietyShareStatus.AUTO,
                Boolean.TRUE.equals(member.getSocietyShareLocked()),
                member.getSocietyShareComputed());
    }

    public TontineMemberRespDto withFieldControlled(Boolean controlled) {
        return new TontineMemberRespDto(
                id, tontineSession, client, totalContribution, deliveryStatus, registrationDate, delivery,
                frequency, amount, notes, societyShare, availableContribution, validatedMonths, currentMonthDays,
                operationConsentCode, syncConsentCode, totalDeliveryCollections,
                carnetVerified, carnetVerifiedAt, carnetVerifiedBy, registrationSource, selfRegistered,
                controlled, projectedBalance, societyShareOverride, societyShareStatus, societyShareLocked, societyShareComputed);
    }

    public TontineMemberRespDto withProjectedBalance(Double balance) {
        return new TontineMemberRespDto(
                id, tontineSession, client, totalContribution, deliveryStatus, registrationDate, delivery,
                frequency, amount, notes, societyShare, availableContribution, validatedMonths, currentMonthDays,
                operationConsentCode, syncConsentCode, totalDeliveryCollections,
                carnetVerified, carnetVerifiedAt, carnetVerifiedBy, registrationSource, selfRegistered,
                fieldControlled, balance, societyShareOverride, societyShareStatus, societyShareLocked, societyShareComputed);
    }

    /**
     * Les requêtes JPQL {@code LEFT JOIN tm.delivery d} + {@code new TontineDeliveryRespDto(d.id, …)}
     * construisent l'objet même sans livraison : on renvoie alors {@code delivery = null}.
     */
    public TontineMemberRespDto withoutPhantomDelivery() {
        if (delivery == null || delivery.id() != null) {
            return this;
        }
        return new TontineMemberRespDto(
                id, tontineSession, client, totalContribution, deliveryStatus, registrationDate, null,
                frequency, amount, notes, societyShare, availableContribution, validatedMonths, currentMonthDays,
                operationConsentCode, syncConsentCode, totalDeliveryCollections,
                carnetVerified, carnetVerifiedAt, carnetVerifiedBy, registrationSource, selfRegistered,
                fieldControlled, projectedBalance, societyShareOverride, societyShareStatus, societyShareLocked, societyShareComputed);
    }

    /** Même membre avec une livraison remplacée (ex. livraison enrichie de ses articles). */
    public TontineMemberRespDto withDelivery(TontineDeliveryRespDto newDelivery) {
        return new TontineMemberRespDto(
                id, tontineSession, client, totalContribution, deliveryStatus, registrationDate, newDelivery,
                frequency, amount, notes, societyShare, availableContribution, validatedMonths, currentMonthDays,
                operationConsentCode, syncConsentCode, totalDeliveryCollections,
                carnetVerified, carnetVerifiedAt, carnetVerifiedBy, registrationSource, selfRegistered,
                fieldControlled, projectedBalance, societyShareOverride, societyShareStatus, societyShareLocked, societyShareComputed);
    }

    public static Page<TontineMemberRespDto> fromTontineMembers(Page<TontineMember> members) {
        if (Objects.isNull(members)) {
            return null;
        }
        return members.map(TontineMemberRespDto::fromTontineMember);
    }
}
