package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.util.List;

public record FinanceDashboardView(
        BigDecimal dueToday,
        BigDecimal depositedToday,
        long unsettledCommercials,
        long openGaps,
        BigDecimal openGapAmount,
        long pendingSessions,
        long pendingRemittances,
        boolean yesterdayClosed,
        boolean previousMonthClosed,
        List<TreasuryBalanceView> accounts,
        List<FinanceAttentionView> attentions) {
}
