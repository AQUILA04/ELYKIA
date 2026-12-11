package com.optimize.elykia.core.dto;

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
    /**
     * Commande à laquelle le complément est rattaché, si elle est déjà connue du serveur.
     */
    private Long deliveryId;
    /**
     * Référence de la commande créée sur le téléphone. Obligatoire quand l'identifiant n'est pas encore connu,
     * pour que le complément et la commande se retrouvent quel que soit l'ordre de synchro.
     */
    private String deliveryReference;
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

    /**
     * V2 uniquement : indique que le surplus doit ouvrir le mois suivant une fois 31 jours atteints.
     */
    private Boolean advanceToNextMonth = Boolean.FALSE;
}
