package com.optimize.elykia.sale.web.dto;

public record PosCashSaleResponse(
        Long id,
        String reference,
        String authenticityCode,
        double totalAmount,
        String clientName,
        boolean pendingWarehouseDelivery) {
}
