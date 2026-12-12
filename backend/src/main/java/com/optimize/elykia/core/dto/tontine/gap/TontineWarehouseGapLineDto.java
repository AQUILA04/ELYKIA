package com.optimize.elykia.core.dto.tontine.gap;

public record TontineWarehouseGapLineDto(
        long articleId,
        String articleName,
        int quantity,
        int warehouseAvailable,
        int shortage) {
}
