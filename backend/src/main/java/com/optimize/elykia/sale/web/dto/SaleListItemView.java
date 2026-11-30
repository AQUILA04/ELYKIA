package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;

public record SaleListItemView(
        Long id,
        String reference,
        String type,
        String channel,
        String status,
        String clientName,
        String commercial,
        LocalDate date,
        double totalAmount,
        double remaining,
        boolean pendingWarehouseDelivery) {
}
