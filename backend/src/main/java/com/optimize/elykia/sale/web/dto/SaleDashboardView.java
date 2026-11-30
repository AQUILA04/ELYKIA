package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;
import java.util.List;

public record SaleDashboardView(
        LocalDate from,
        LocalDate to,
        List<Bucket> byType,
        long awaitingDelivery) {

    public record Bucket(String type, long count, double amount) {
    }
}
