package com.optimize.elykia.finance.web.dto;

import com.optimize.elykia.finance.api.AgencyDayCheck;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AgencyClosureSheet(
        LocalDate date,
        String status,
        BigDecimal total,
        List<CashAccountClosureView> accounts,
        List<AgencyDayCheck> checks) {
}
