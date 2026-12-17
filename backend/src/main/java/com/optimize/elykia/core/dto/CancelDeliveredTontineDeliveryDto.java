package com.optimize.elykia.core.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CancelDeliveredTontineDeliveryDto {

    @NotBlank(message = "Le motif d'annulation est obligatoire.")
    @Size(max = 1000, message = "Le motif ne peut pas dépasser 1000 caractères.")
    private String reason;
}
