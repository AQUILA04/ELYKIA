package com.optimize.elykia.sale.web.dto;

import java.time.LocalDateTime;

public record SaleSyncFailureView(
        Long id,
        String saleReference,
        String commercial,
        String message,
        LocalDateTime occurredAt) {
}
