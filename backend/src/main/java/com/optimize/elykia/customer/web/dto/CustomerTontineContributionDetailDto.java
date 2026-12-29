package com.optimize.elykia.customer.web.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class CustomerTontineContributionDetailDto {
    private String memberId;
    private Integer sessionYear;
    private String sessionName;
    private String deliveryStatus;
    private String sessionStatus;
    private double dailyStake;
    private double totalContribution;
    private double availableContribution;
    private int validatedMonths;
    private int currentMonthDays;
    private String registrationDate;
    private String sessionStartDate;
    private String sessionEndDate;
    private List<CustomerTontineMonthlySummaryDto> monthlySummaries;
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

    public void applyProgress(CustomerTontinePackProgressDto progress) {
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
