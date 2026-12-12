package com.optimize.elykia.core.dto.tontine.gap;

public record TontineStockGapCreatedDto(
        Long id,
        String reference,
        String commercial,
        int articles,
        int units) {
}
