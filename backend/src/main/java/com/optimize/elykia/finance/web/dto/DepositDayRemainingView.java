package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DepositDayRemainingView(
        LocalDate businessDate,
        String state,
        BigDecimal credit,
        BigDecimal tontine,
        BigDecimal adhesion,
        BigDecimal tontineMembershipFee,
        BigDecimal fieldControl,
        BigDecimal remaining) {
}
