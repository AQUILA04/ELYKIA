package com.optimize.elykia.customer.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerTontineJoinRequest {

    /** Session à rejoindre. Absente : la session annuelle de l'année. */
    private Long sessionId;

    @NotNull
    @DecimalMin(value = "100.0", message = "La mise journalière minimale est de 100 FCFA.")
    private Double dailyStake;

    /** Pack prédéfini choisi (nullable = formule libre, CH-14 A). */
    private Long tontinePackId;

    /** Choix d'articles du pack ; absent : l'article par défaut de chaque poste. */
    private java.util.List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.PackChoiceRequest> packChoices;

    @Valid
    private CustomerTontineInitialPaymentRequest initialPayment;

    @Valid
    private CustomerAutomaticInitialPaymentRequest automaticInitialPayment;

    /** Droit d'entrée déclaré. Doit égaler le tarif espace client de la session. */
    private Double membershipFeeAmount;
}
