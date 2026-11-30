package com.optimize.elykia.sale.web.dto;

public record SaleSyncDisputeBody(
        Long agencyId,
        String saleReference,
        String commercialUsername,
        String reason,
        String payload) {
}
