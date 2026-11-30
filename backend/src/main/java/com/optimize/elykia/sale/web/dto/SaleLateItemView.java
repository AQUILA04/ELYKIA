package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;

public record SaleLateItemView(
        Long id,
        String reference,
        String commercial,
        LocalDate expectedEnd,
        long daysLate,
        double remaining) {
}
