package com.optimize.elykia.tontine.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LinkedTontineOrderDto(
        Long id,
        String reference,
        String clientName,
        String status,
        LocalDate plannedDeliveryDate,
        BigDecimal totalAmount
) {
}
