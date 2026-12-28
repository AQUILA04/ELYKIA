package com.optimize.elykia.tontine.web.dto.gap;

public record TontineWarehouseGapLineDto(
        long articleId,
        String articleName,
        int quantity,
        int warehouseAvailable,
        int shortage) {
}
