package com.optimize.elykia.tontine.web.dto.gap;

public record TontineStockGapCreatedDto(
        Long id,
        String reference,
        String commercial,
        int articles,
        int units) {
}
