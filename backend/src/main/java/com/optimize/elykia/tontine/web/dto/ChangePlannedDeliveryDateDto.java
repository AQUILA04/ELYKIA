package com.optimize.elykia.tontine.web.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class ChangePlannedDeliveryDateDto {
    @NotNull
    private LocalDate plannedDeliveryDate;
}
