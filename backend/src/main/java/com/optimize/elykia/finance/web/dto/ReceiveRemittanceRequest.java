package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record ReceiveRemittanceRequest(BigDecimal recountedAmount, String note) {
}
