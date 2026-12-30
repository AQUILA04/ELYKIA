package com.optimize.elykia.tontine.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.time.LocalDate;

@Data
public class TontineCollectionDto {
    @NotNull(message = "L'ID du membre ne peut pas être nul.")
    private Long memberId;

    @NotNull(message = "Le montant ne peut pas être nul.")
    @Positive(message = "Le montant doit être positif.")
    private Double amount;
    private Boolean isDeliveryCollection = Boolean.FALSE;
    private Long deliveryId;
    private String deliveryReference;
    /** Membre à plusieurs packs : offres que ce versement couvre. Vide : tous les packs. */
    private java.util.Set<Long> coveredPackIds;
    /** Versement d'une montée de pack : posé par le serveur, couvre plusieurs jours d'un coup. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean packRegularization;
    private String reference;
    private String notes;
    private String operationConsentCode;
    private Double confirmedAmount;
    /** Moment réel de la collecte sur le terrain (optionnel, ignoré s'il est dans le futur). */
    private java.time.LocalDateTime operationDate;
    private String syncConsentCode;
    @Positive(message = "La mise de rattrapage doit être positive.")
    private Double catchupDailyStake;

    /**
     * Date métier de la collecte (rattrapage). Si absent, la collecte est enregistrée à la date du jour.
     */
    private LocalDate collectionDate;

    /** Jour de cotisation explicite (alias prioritaire de collectionDate — lot 5). */
    private LocalDate cotisationDate;

    /** Jour réel d'encaissement (date d'entrée en caisse Finance — lot 5). */
    private LocalDate receivedOn;

    /**
     * V2 uniquement : indique que le surplus doit ouvrir le mois suivant une fois 31 jours atteints.
     */
    private Boolean advanceToNextMonth = Boolean.FALSE;
}
