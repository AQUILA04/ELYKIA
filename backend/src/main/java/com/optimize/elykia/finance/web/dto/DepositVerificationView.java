package com.optimize.elykia.finance.web.dto;

public record DepositVerificationView(boolean authentic, String message, FinanceDepositDetailView deposit) {

    public static DepositVerificationView unknown() {
        return new DepositVerificationView(false, "Ce reçu ne provient pas d'Elykia.", null);
    }
}
