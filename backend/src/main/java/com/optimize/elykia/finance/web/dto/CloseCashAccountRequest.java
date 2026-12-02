package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CloseCashAccountRequest(
        Long accountId,
        LocalDate businessDate,
        BigDecimal countedAmount,
        List<BillLineRequest> lines,
        String note) {
}
