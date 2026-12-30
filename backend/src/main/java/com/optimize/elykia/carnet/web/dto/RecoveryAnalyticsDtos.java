package com.optimize.elykia.carnet.web.dto;

import com.optimize.elykia.carnet.domain.FieldDayPlanStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class RecoveryAnalyticsDtos {

    private RecoveryAnalyticsDtos() {}

    public record AgingBucketView(
            String code,
            String label,
            int minDays,
            Integer maxDays,
            int creditsCount,
            BigDecimal remainingAmount,
            double sharePercent
    ) {}

    public record AgingSummaryView(
            int totalCreditsCount,
            BigDecimal totalRemainingAmount,
            List<AgingBucketView> buckets
    ) {}

    public record PreDelinquencyItemView(
            Long creditId,
            String reference,
            String clientName,
            String clientPhone,
            String quarter,
            String commercialUsername,
            LocalDate expectedEndDate,
            long daysToDue,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal remainingAmount,
            double paidRatioPercent,
            String riskReason
    ) {}

    public record RiskMatrixRowView(
            String key,
            String label,
            int lateCreditsCount,
            BigDecimal lateRemainingAmount,
            int pendingEcartsCount,
            long brokenPromisesCount
    ) {}

    public record RiskMatrixView(
            List<RiskMatrixRowView> byCommercial,
            List<RiskMatrixRowView> byQuarter
    ) {}

    public record TourHistoryItemView(
            Long planId,
            LocalDate planDate,
            String recoveryManagerUsername,
            FieldDayPlanStatus status,
            List<String> commercialUsernames,
            List<String> quarters,
            long visitsCount,
            int operationsCount,
            BigDecimal collectedAmount
    ) {}
}
