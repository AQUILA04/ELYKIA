package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record ReceiveSessionRemittanceRequest(
        BigDecimal recountedCash,
        BigDecimal recountedFlooz,
        BigDecimal recountedMixx,
        String note) {
}
