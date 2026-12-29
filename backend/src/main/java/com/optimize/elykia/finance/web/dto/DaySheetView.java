package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record DaySheetView(
        boolean signed,
        String commercialUsername,
        LocalDate businessDate,
        BigDecimal credit,
        BigDecimal tontine,
        BigDecimal adhesion,
        BigDecimal fieldControl,
        BigDecimal tontineMembershipFee,
        String note,
        LocalDateTime signedAt) {
}
