package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DepositPreviewView(
        String commercialUsername,
        BigDecimal expected,
        BigDecimal counted,
        BigDecimal surplusAmount,
        List<DepositDayRemainingView> days,
        List<DepositAllocationView> proposed) {
}
