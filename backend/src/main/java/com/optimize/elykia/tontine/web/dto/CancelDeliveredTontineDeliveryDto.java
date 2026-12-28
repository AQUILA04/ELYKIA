package com.optimize.elykia.tontine.web.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CancelDeliveredTontineDeliveryDto {
    @NotBlank
    private String reason;
}
