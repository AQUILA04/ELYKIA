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
        double mobileMoneyAmount,
        String closedBy,
        LocalDateTime closedAt,
        String waiverNote) {
}
