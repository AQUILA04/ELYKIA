package com.optimize.elykia.sale.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SpecialDailyStakeUnitDto {
    private Long clientId;
    @NotNull(message = "Le montant de la mise est obligatoire")
    private Double amount;
    @NotNull(message = "L'identifiant du credit ne peut être nulle")
    private Long creditId;
    @NotBlank(message = "La référence du recouvrement est obligatoire !")
    private String recoveryId; // Mobile recovery ID
    private Double reliquatGeneratedAmount = 0.0;
    private Double reliquatUsedAmount = 0.0;
    private String operationConsentCode;
    private Double confirmedAmount;
    /** Moment réel de la mise sur le terrain (optionnel, ignoré s'il est dans le futur). */
    private java.time.LocalDateTime operationDate;
}
