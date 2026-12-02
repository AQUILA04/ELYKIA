package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record CloseMonthRequest(BigDecimal statementBalance, String note) {
}
