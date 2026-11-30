package com.optimize.elykia.sale.web.dto;

import java.time.LocalDateTime;

public record SaleRequestView(
        String kind,
        Long id,
        Long saleId,
        String reference,
        Double amount,
        String refundMode,
        String reason,
        String status,
        String requestedBy,
        LocalDateTime requestedAt) {
}
