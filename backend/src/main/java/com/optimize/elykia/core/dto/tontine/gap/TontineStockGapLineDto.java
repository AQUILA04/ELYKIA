package com.optimize.elykia.core.dto.tontine.gap;

public record TontineStockGapLineDto(
        String commercial,
        long articleId,
        String articleName,
        int need,
        int available,
        int promisedBefore,
        int pending,
        int validated,
        int gap,
        int requestable,
        int warehouseAvailable) {

    public boolean warehouseStockout() {
        return warehouseAvailable <= 0;
    }
}
