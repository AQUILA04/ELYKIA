package com.optimize.elykia.client.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientRegistrationSource;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.enumeration.SecretaryVerificationStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

public record ClientRespDto(Long id, String firstname, String lastname, String address, String phone,
                            String cardID, String cardType, LocalDate dateOfBirth, String contactPersonName,
                            String contactPersonPhone, String contactPersonAddress, String collector, String quarter,
                            Boolean creditInProgress, Boolean businessCreditInProgress, Boolean businessCreditAuthorized,
                            String businessCreditAuthorizedBy, LocalDateTime businessCreditAuthorizedAt,
                            String occupation, ClientType clientType, Double latitude,
                            Double longitude, String mll, LocalDate syncDate, String code, String profilPhotoUrl,
                            String cardPhotoUrl, String tontineCollector,
                            @JsonFormat(pattern = "yyyy-MM-dd") LocalDateTime createdAt,
                            String profilPhotoThumbUrl, String cardPhotoThumbUrl,
                            ClientRegistrationSource registrationSource,
                            ClientActivationStatus activationStatus,
                            LocalDateTime capturedAt,
                            LocalDateTime lastRenewedAt,
                            boolean phoneVerifiedWithClient,
                            Integer activeCycleYear,
                            SecretaryVerificationStatus secretaryVerificationStatus,
                            LocalDateTime secretaryVerifiedAt,
                            String secretaryVerifiedBy,
                            String secretaryVerificationNote
) {

    /** Constructeur de compatibilité à 32 arguments pour les projections historiques. */
    public ClientRespDto(Long id, String firstname, String lastname, String address, String phone,
                         String cardID, String cardType, LocalDate dateOfBirth, String contactPersonName,
                         String contactPersonPhone, String contactPersonAddress, String collector, String quarter,
                         Boolean creditInProgress, Boolean businessCreditInProgress, Boolean businessCreditAuthorized,
                         String businessCreditAuthorizedBy, LocalDateTime businessCreditAuthorizedAt,
                         String occupation, ClientType clientType, Double latitude,
                         Double longitude, String mll, LocalDate syncDate, String code, String profilPhotoUrl,
                         String cardPhotoUrl, String tontineCollector,
                         LocalDateTime createdAt,
                         String profilPhotoThumbUrl, String cardPhotoThumbUrl,
                         ClientRegistrationSource registrationSource) {
        this(id, firstname, lastname, address, phone, cardID, cardType, dateOfBirth, contactPersonName,
                contactPersonPhone, contactPersonAddress, collector, quarter, creditInProgress,
                businessCreditInProgress, businessCreditAuthorized, businessCreditAuthorizedBy,
                businessCreditAuthorizedAt, occupation, clientType, latitude, longitude, mll, syncDate, code,
                profilPhotoUrl, cardPhotoUrl, tontineCollector, createdAt, profilPhotoThumbUrl, cardPhotoThumbUrl,
                registrationSource, ClientActivationStatus.ACTIVE, null, null, false, null,
                SecretaryVerificationStatus.NOT_REQUIRED, null, null, null);
    }

    /** Constructeur de compatibilité à 37 arguments pour les projections pré-Lot 2. */
    public ClientRespDto(Long id, String firstname, String lastname, String address, String phone,
                         String cardID, String cardType, LocalDate dateOfBirth, String contactPersonName,
                         String contactPersonPhone, String contactPersonAddress, String collector, String quarter,
                         Boolean creditInProgress, Boolean businessCreditInProgress, Boolean businessCreditAuthorized,
                         String businessCreditAuthorizedBy, LocalDateTime businessCreditAuthorizedAt,
                         String occupation, ClientType clientType, Double latitude,
                         Double longitude, String mll, LocalDate syncDate, String code, String profilPhotoUrl,
                         String cardPhotoUrl, String tontineCollector,
                         LocalDateTime createdAt,
                         String profilPhotoThumbUrl, String cardPhotoThumbUrl,
                         ClientRegistrationSource registrationSource,
                         ClientActivationStatus activationStatus,
                         LocalDateTime capturedAt,
                         LocalDateTime lastRenewedAt,
                         boolean phoneVerifiedWithClient,
                         Integer activeCycleYear) {
        this(id, firstname, lastname, address, phone, cardID, cardType, dateOfBirth, contactPersonName,
                contactPersonPhone, contactPersonAddress, collector, quarter, creditInProgress,
                businessCreditInProgress, businessCreditAuthorized, businessCreditAuthorizedBy,
                businessCreditAuthorizedAt, occupation, clientType, latitude, longitude, mll, syncDate, code,
                profilPhotoUrl, cardPhotoUrl, tontineCollector, createdAt, profilPhotoThumbUrl, cardPhotoThumbUrl,
                registrationSource, activationStatus, capturedAt, lastRenewedAt, phoneVerifiedWithClient, activeCycleYear,
                SecretaryVerificationStatus.NOT_REQUIRED, null, null, null);
    }

    @JsonIgnore
    public static ClientRespDto fromId(Long id) {
        return new ClientRespDto(id, null, null, null, null, null, null,
                null, null, null, null, null,
                null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null,
                ClientActivationStatus.ACTIVE, null, null, false, null,
                SecretaryVerificationStatus.NOT_REQUIRED, null, null, null);
    }

    @JsonIgnore
    public static ClientRespDto withFirstnameAndLastname(Long id, String firstname, String lastname) {
        return new ClientRespDto(id, firstname, lastname, null, null, null, null,
                null, null, null, null, null,
                null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null,
                ClientActivationStatus.ACTIVE, null, null, false, null,
                SecretaryVerificationStatus.NOT_REQUIRED, null, null, null);
    }

    @JsonIgnore
    public static ClientRespDto fromClient(Client client) {
        if (Objects.isNull(client)) {
            return null;
        }
        ClientRegistrationSource source = client.getRegistrationSource() != null
                ? client.getRegistrationSource()
                : ClientRegistrationSource.STAFF;
        ClientActivationStatus status = client.getActivationStatus();
        SecretaryVerificationStatus verificationStatus = client.getSecretaryVerificationStatus() != null
                ? client.getSecretaryVerificationStatus()
                : SecretaryVerificationStatus.NOT_REQUIRED;
        return new ClientRespDto(client.getId(), client.getFirstname(), client.getLastname(), client.getAddress(),
                client.getPhone(), client.getCardID(), client.getCardType(),
                client.getDateOfBirth(), client.getContactPersonName(), client.getContactPersonPhone(),
                client.getContactPersonAddress(), client.getCollector(),
                client.getQuarter(), client.getCreditInProgress(), client.isBusinessCreditInProgress(),
                client.isBusinessCreditAuthorized(), client.getBusinessCreditAuthorizedBy(),
                client.getBusinessCreditAuthorizedAt(), client.getOccupation(), client.getClientType(),
                client.getLatitude(), client.getLongitude(), client.getMll(), client.getSyncDate(),
                client.getCode(), client.getProfilPhotoUrl(), client.getCardPhotoUrl(),
                client.getTontineCollector(), client.getCreatedDate(),
                client.getProfilPhotoThumbUrl(), client.getCardPhotoThumbUrl(),
                source, status, client.getCapturedAt(), client.getLastRenewedAt(),
                client.isPhoneVerifiedWithClient(), client.getActiveCycleYear(),
                verificationStatus, client.getSecretaryVerifiedAt(),
                client.getSecretaryVerifiedBy(), client.getSecretaryVerificationNote());
    }
}
