package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SessionRemittanceView(
        Long id,
        Long sessionId,
        String cashierUsername,
        LocalDate businessDate,
        BigDecimal expectedCash,
        BigDecimal expectedFlooz,
        BigDecimal expectedMixx,
        BigDecimal recountedCash,
        BigDecimal recountedFlooz,
        BigDecimal recountedMixx,
        BigDecimal gapAmount,
        String gapNote,
        String status,
        String receivedBy) {
}
