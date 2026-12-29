package com.optimize.elykia.customer.web.dto;

import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import lombok.Getter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
public class CustomerTontineContributionSummaryDto {
    private String memberId;
    private Integer sessionYear;
    private String deliveryStatus;
    private Double dailyStake;
    private Double totalContribution;
    private Double availableContribution;
    private Integer validatedMonths;
    private Integer currentMonthDays;
    private String registrationDate;
    private String sessionStartDate;
    private String sessionEndDate;
    private String sessionStatus;
    private String sessionName;
    private String deliveryStatusLabel;
    private Long packId;
    private String packName;
    private Double packPrice;
    private Integer packProgressPercent;
    private String packProgressStatus;
    private String packProgressStatusLabel;
    private Integer sessionMonthCount;
    private Integer remainingSessionMonths;
    private Integer progressPercent;
    private String progressKind;

    public CustomerTontineContributionSummaryDto(
            Long memberId,
            Integer sessionYear,
            TontineMemberDeliveryStatus deliveryStatus,
            Double dailyStake,
            Double totalContribution,
            Double availableContribution,
            Integer validatedMonths,
            Integer currentMonthDays,
            LocalDateTime registrationDate,
            LocalDate sessionStartDate,
            LocalDate sessionEndDate,
            TontineSessionStatus sessionStatus,
            String sessionName) {
        this.memberId = memberId != null ? String.valueOf(memberId) : null;
        this.sessionYear = sessionYear;
        this.deliveryStatus = deliveryStatus != null ? deliveryStatus.name() : null;
        this.dailyStake = dailyStake;
        this.totalContribution = totalContribution;
        this.availableContribution = availableContribution;
        this.validatedMonths = validatedMonths;
        this.currentMonthDays = currentMonthDays;
        this.registrationDate = registrationDate != null ? registrationDate.toString() : null;
        this.sessionStartDate = sessionStartDate != null ? sessionStartDate.toString() : null;
        this.sessionEndDate = sessionEndDate != null ? sessionEndDate.toString() : null;
        this.sessionStatus = sessionStatus != null ? sessionStatus.name() : null;
        this.sessionName = sessionName;
        this.deliveryStatusLabel = deliveryStatus != null
                ? com.optimize.elykia.customer.application.CustomerTontineLabels.deliveryStatus(deliveryStatus)
                : null;
    }

    public void applyProgress(com.optimize.elykia.customer.web.dto.CustomerTontinePackProgressDto progress) {
        if (progress == null) {
            return;
        }
        this.deliveryStatusLabel = progress.getDeliveryStatusLabel();
        this.packId = progress.getPackId();
        this.packName = progress.getPackName();
        this.packPrice = progress.getPackPrice();
        this.packProgressPercent = progress.getPackProgressPercent();
        this.packProgressStatus = progress.getPackProgressStatus();
        this.packProgressStatusLabel = progress.getPackProgressStatusLabel();
        this.sessionMonthCount = progress.getSessionMonthCount();
        this.remainingSessionMonths = progress.getRemainingSessionMonths();
        this.progressPercent = progress.getProgressPercent();
        this.progressKind = progress.getProgressKind();
    }
}
