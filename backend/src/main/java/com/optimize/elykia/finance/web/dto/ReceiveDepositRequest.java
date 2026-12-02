package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ReceiveDepositRequest(
        String commercialUsername,
        String idempotencyKey,
        List<BillLineRequest> bills,
        List<MobilePaymentRequest> mobilePayments,
        List<AllocationLineRequest> allocations) {
}
