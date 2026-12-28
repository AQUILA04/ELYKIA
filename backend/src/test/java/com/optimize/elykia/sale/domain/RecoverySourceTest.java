package com.optimize.elykia.sale.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecoverySourceTest {

    @Test
    void cashSaleDoesNotFeedTheCommercialDailyReport() {
        assertFalse(RecoverySource.INITIAL_SALE.publishesCommercialDailyReport(true));
        assertFalse(RecoverySource.INITIAL_SALE.publishesCommercialDailyReport(false));
        assertTrue(RecoverySource.MOBILE_SYNC.publishesCommercialDailyReport(false));
    }
}
