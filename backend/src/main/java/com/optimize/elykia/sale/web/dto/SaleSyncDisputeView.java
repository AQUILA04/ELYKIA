package com.optimize.elykia.sale.web.dto;

import java.time.LocalDateTime;

public record SaleSyncDisputeView(
        Long id,
        String saleReference,
        String commercial,
        String reason,
        String status,
        LocalDateTime openedAt,
        String decisionNote) {
}
