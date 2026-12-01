package com.optimize.elykia.finance.web.dto;

import java.math.BigDecimal;

public record TreasuryAccountView(
        Long id,
        String kind,
        String label,
        String externalReference,
        BigDecimal balance,
        boolean attention,
        String attentionMessage) {
}
