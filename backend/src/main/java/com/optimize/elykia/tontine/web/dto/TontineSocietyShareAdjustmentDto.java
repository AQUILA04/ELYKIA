package com.optimize.elykia.tontine.web.dto;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustment;
import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentOutcome;
import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentSource;
import com.optimize.elykia.tontine.domain.TontineSocietyShareStatus;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/** Une saisie de part société (historique) et, en réponse à une saisie, l'état du membre après. */
@Data
@Builder
public class TontineSocietyShareAdjustmentDto {
    private Long id;
    private Long tontineMemberId;
    private String reference;
    private String deliveryReference;
    private TontineSocietyShareAdjustmentSource source;
    private TontineSocietyShareAdjustmentOutcome outcome;
    private Boolean supervisor;
    private Double regularContribution;
    private Double computedSocietyShare;
    private Double previousSocietyShare;
    private Double declaredSocietyShare;
    private Double newSocietyShare;
    private Double delta;
    private Double previousAvailable;
    private Double newAvailable;
    private String comment;
    private String adjustedBy;
    private LocalDateTime adjustedAt;
    private String commercialUsername;

    /** Etat du membre après la saisie (réponse uniquement). */
    private TontineSocietyShareStatus memberSocietyShareStatus;
    private Boolean memberSocietyShareLocked;
    private Double memberSocietyShare;
    private Double memberAvailableContribution;
    private Double memberProjectedBalance;
    /** Message à afficher tel quel sur l'écran. */
    private String message;

    public static TontineSocietyShareAdjustmentDto from(TontineSocietyShareAdjustment a) {
        return TontineSocietyShareAdjustmentDto.builder()
                .id(a.getId())
                .tontineMemberId(a.getTontineMemberId())
                .reference(a.getReference())
                .deliveryReference(a.getDeliveryReference())
                .source(a.getSource())
                .outcome(a.getOutcome())
                .supervisor(Boolean.TRUE.equals(a.getSupervisor()))
                .regularContribution(TontineMoney.toNullableDouble(a.getRegularContribution()))
                .computedSocietyShare(TontineMoney.toNullableDouble(a.getComputedSocietyShare()))
                .previousSocietyShare(TontineMoney.toNullableDouble(a.getPreviousSocietyShare()))
                .declaredSocietyShare(TontineMoney.toNullableDouble(a.getDeclaredSocietyShare()))
                .newSocietyShare(TontineMoney.toNullableDouble(a.getNewSocietyShare()))
                .delta(TontineMoney.toNullableDouble(a.getDelta()))
                .previousAvailable(TontineMoney.toNullableDouble(a.getPreviousAvailable()))
                .newAvailable(TontineMoney.toNullableDouble(a.getNewAvailable()))
                .comment(a.getComment())
                .adjustedBy(a.getAdjustedBy())
                .adjustedAt(a.getAdjustedAt())
                .commercialUsername(a.getCommercialUsername())
                .build();
    }
}
