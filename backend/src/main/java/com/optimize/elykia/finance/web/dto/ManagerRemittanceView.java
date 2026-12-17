package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ManagerRemittanceView(
        Long id,
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal calculatedAmount,
        BigDecimal countedAmount,
        BigDecimal recountedAmount,
        String gapNote,
        String status,
        boolean declaredByManager,
        String submittedBy,
        String receivedBy,
        String documentNumber) {
}
