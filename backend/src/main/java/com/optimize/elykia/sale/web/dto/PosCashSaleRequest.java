package com.optimize.elykia.sale.web.dto;

import java.util.List;

public record PosCashSaleRequest(
        Long clientId,
        String counterCustomerName,
        String counterCustomerPhone,
        Double discountAmount,
        List<Line> lines,
        List<Payment> payments) {

    public record Line(Long articleId, Integer quantity) {
    }

    public record Payment(String mode, Double amount, String externalReference) {
    }
}
