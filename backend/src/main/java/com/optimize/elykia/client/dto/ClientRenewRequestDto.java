package com.optimize.elykia.client.dto;

import com.optimize.elykia.client.enumeration.ClientChangeSource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Payload de renouvellement complet d'un client dormant ou archivé (Modules 4 & 5, RG-01..RG-29).
 */
public record ClientRenewRequestDto(
        @NotBlank(message = "Le prénom du client est obligatoire.") String firstname,
        @NotBlank(message = "Le nom du client est obligatoire.") String lastname,
        @NotBlank(message = "L'adresse du client est obligatoire.") String address,
        @NotBlank(message = "Le numéro de téléphone du client est obligatoire.") String phone,
        @NotBlank(message = "Le numéro de pièce d'identité est obligatoire.") String cardID,
        @NotBlank(message = "Le type de pièce d'identité est obligatoire.") String cardType,
        @NotNull(message = "La date de naissance est obligatoire.") LocalDate dateOfBirth,
        @NotBlank(message = "Le quartier est obligatoire.") String quarter,
        @NotBlank(message = "La profession est obligatoire.") String occupation,
        String contactPersonName,
        String contactPersonPhone,
        String contactPersonAddress,
        Double latitude,
        Double longitude,
        String mll,
        String collector,
        String tontineCollector,
        boolean phoneVerifiedWithClient,
        String profilPhoto,
        String cardPhoto,
        LocalDateTime capturedAt,
        ClientChangeSource source
) {
}
