package com.optimize.elykia.core.dto.stock;

public record TontineRequestCoverageDto(
        long articleId,
        String articleName,
        int requested,
        int onLinkedOrders,
        int uncovered,
        int warehouseAvailable) {

    public boolean warehouseStockout() {
        return warehouseAvailable <= 0 && onLinkedOrders > 0;
    }
}
