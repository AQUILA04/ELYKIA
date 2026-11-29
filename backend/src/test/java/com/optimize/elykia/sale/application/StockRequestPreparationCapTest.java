package com.optimize.elykia.sale.application;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Une demande préparée ne sort que le prélevé, quel que soit l'écran qui livre (ancien, mobile, v2). */
class StockRequestPreparationCapTest {

    @Test
    void withoutPreparation_everythingMobilizableLeaves() {
        assertEquals(8, StockRequestService.capByPreparation(new HashMap<>(), 7L, 8, 10));
    }

    @Test
    void preparedQuantity_capsDelivery_acrossDuplicateLines() {
        Map<Long, Integer> caps = new HashMap<>(Map.of(7L, 5));
        assertEquals(5, StockRequestService.capByPreparation(caps, 7L, 8, 3), "5 mobilisables, la ligne en sort 3");
        assertEquals(2, StockRequestService.capByPreparation(caps, 7L, 8, 4), "reste du prélevé pour la 2e ligne");
        assertEquals(0, StockRequestService.capByPreparation(caps, 7L, 8, 4));
    }
}
