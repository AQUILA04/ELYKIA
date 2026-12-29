package com.optimize.elykia.tontine.web.dto;

import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentMode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class TontineSessionUpdateDto {

    @Size(max = 120, message = "Le nom de la session ne peut pas dépasser 120 caractères.")
    private String name;

    @NotNull(message = "La date de début ne peut pas être nulle.")
    private LocalDate startDate;

    @NotNull(message = "La date de fin ne peut pas être nulle.")
    private LocalDate endDate;

    /** Facultatif : absent, le mode de réajustement de la part société ne change pas. */
    private TontineSocietyShareAdjustmentMode societyShareAdjustmentMode;

    /** Facultatif : absent, le tarif staff ne change pas. 0 = adhésion gratuite. */
    private java.math.BigDecimal membershipFeeStaff;

    /** Facultatif : absent, le tarif espace client ne change pas. 0 = adhésion gratuite. */
    private java.math.BigDecimal membershipFeeCustomerSpace;
}
