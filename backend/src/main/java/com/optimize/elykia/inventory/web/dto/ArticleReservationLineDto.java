package com.optimize.elykia.inventory.web.dto;

import java.time.LocalDateTime;

public record ArticleReservationLineDto(
        long id,
        int quantity,
        String sourceType,
        String sourceLabel,
        Long sourceId,
        String reference,
        String commercial,
        String clientName,
        String clientType,
        LocalDateTime reservedAt,
        boolean attributable) {
}
