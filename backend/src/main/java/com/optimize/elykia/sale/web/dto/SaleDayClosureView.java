package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record SaleDayClosureView(
        LocalDate date,
        String status,
        List<SaleDayCheckView> checks,
        List<SaleDayTotalView> salesByType,
        double cashAmount,
        double floozAmount,
        double mixxByYasAmount,
        double mobileMoneyAmount,
        double discountAmount,
        double merchandiseRevenue,
        java.time.LocalTime closeDeadline,
        boolean pastDeadline,
        String closedBy,
        LocalDateTime closedAt,
        String waiverNote) {
}
