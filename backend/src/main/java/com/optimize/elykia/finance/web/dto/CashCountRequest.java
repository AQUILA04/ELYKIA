package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CashCountRequest(
        Long accountId,
        LocalDate businessDate,
        List<BillLineRequest> lines,
        BigDecimal countedAmount,
        String note) {
}
