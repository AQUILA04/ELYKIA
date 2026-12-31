package com.optimize.elykia.tontine.web.dto;

import com.optimize.elykia.tontine.domain.TontineMemberFrequency;
import com.optimize.elykia.tontine.domain.TontineMemberUpdateScope;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TontineMemberDto {
    @NotNull(message = "L'ID du client ne peut pas être nul.")
    private Long clientId;
    /** Session cible. Absente : la session annuelle de l'année est utilisée. */
    private Long sessionId;
    private TontineMemberFrequency frequency;
    private Double amount;
    private String notes;
    private Double societyShare;
    private Double availableContribution;
    private Integer validatedMonths;
    private Integer currentMonthDays;
    private Double totalDeliveryCollections;
    private TontineMemberUpdateScope updateScope;
    private String operationConsentCode;
    private String syncConsentCode;
    /** Pack prédéfini choisi à l'adhésion (nullable = formule libre, CH-01 B). */
    private Long tontinePackId;
    /** Plusieurs packs à l'adhésion. Prime sur {@code tontinePackId}. La mise est la somme de leurs mises. */
    private java.util.List<Long> tontinePackIds;
    /** Choix d'articles des packs choisis ; absent : l'article par défaut de chaque poste. */
    private java.util.List<TontinePackDtos.PackChoiceRequest> packChoices;
    /** Droit d'entrée déclaré. Doit égaler le tarif Staff de la session. */
    private Double membershipFeeAmount;
    /** Confirmation d'encaissement du droit d'entrée Staff lorsque le tarif est supérieur à 0. */
    private Boolean membershipFeeConfirmed;
    /** Inscription après clôture accompagnée de son contrôle de carnet (V2-R1) : posé par le serveur seulement. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean lateEnrolmentControlled;
}
