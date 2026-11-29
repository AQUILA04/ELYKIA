package com.optimize.elykia.sale.application;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StockReturnWarehouseQuantityTest {

    @Test
    void withoutCap_entersWholeLine() {
        assertEquals(5, StockReturnService.warehouseQuantity(null, 7L, 5));
    }

    @Test
    void cap_isConsumedLineAfterLine() {
        Map<Long, Integer> remaining = new HashMap<>(Map.of(7L, 6));

        assertEquals(4, StockReturnService.warehouseQuantity(remaining, 7L, 4));
        assertEquals(2, StockReturnService.warehouseQuantity(remaining, 7L, 4));
        assertEquals(0, StockReturnService.warehouseQuantity(remaining, 7L, 4));
        assertEquals(0, StockReturnService.warehouseQuantity(remaining, 8L, 3));
    }
}
