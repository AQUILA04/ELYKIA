package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record OwnDeskView(
        BigDecimal creditBalance,
        List<OwnDepositView> deposits,
        List<OwnGapView> gaps) {
}
