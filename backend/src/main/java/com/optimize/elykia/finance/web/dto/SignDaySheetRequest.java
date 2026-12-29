package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SignDaySheetRequest(
        LocalDate businessDate,
        BigDecimal credit,
        BigDecimal tontine,
        BigDecimal adhesion,
        BigDecimal fieldControl,
        BigDecimal tontineMembershipFee,
        String note) {
}
