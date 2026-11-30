package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;
import java.util.List;

public record SaleSheetView(
        Long id,
        String reference,
        String type,
        String channel,
        String status,
        String clientName,
        String commercial,
        LocalDate date,
        double totalAmount,
        double paid,
        double remaining,
        double discount,
        String authenticityCode,
        boolean pendingWarehouseDelivery,
        List<Line> lines,
        List<Payment> payments) {

    public record Line(Long articleId, String article, int quantity, double unitPrice, double amount) {
    }

    public record Payment(String mode, double amount, String reference) {
    }
}
