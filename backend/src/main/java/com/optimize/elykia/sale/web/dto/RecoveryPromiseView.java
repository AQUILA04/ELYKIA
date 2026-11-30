package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record RecoveryPromiseView(
        Long id,
        Long saleId,
        Double amount,
        LocalDate promisedOn,
        String channel,
        String status,
        String note,
        String createdBy,
        LocalDateTime createdAt) {
}
