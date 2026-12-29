package com.optimize.elykia.customer.web.dto;

import lombok.Builder;
import lombok.Getter;

/**
 * Lecture client de la progression tontine. Aucun coût, aucune marge, aucune part société.
 */
@Getter
@Builder
public class CustomerTontinePackProgressDto {
    private String memberId;
    private Long packId;
    private String packName;
    private Double packPrice;
    private Double availableContribution;
    private Integer packProgressPercent;
    private String packProgressStatus;
    private String packProgressStatusLabel;
    private Integer sessionMonthCount;
    private Integer remainingSessionMonths;
    private Integer validatedMonths;
    private Integer progressPercent;
    private String progressKind;
    private String deliveryStatus;
    private String deliveryStatusLabel;
}
