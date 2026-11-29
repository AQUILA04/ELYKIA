package com.optimize.elykia.inventory.domain;

/**
 * État calculé et persisté d'une position magasin ({@link WarehouseStockPosition}),
 * permettant le filtrage et le tri paginés côté SQL (§10.5).
 */
public enum StockState {
    OUT_OF_STOCK,
    REORDER,
    RESERVED,
    OVERSTOCK,
    DORMANT,
    FROZEN,
    NORMAL
}
