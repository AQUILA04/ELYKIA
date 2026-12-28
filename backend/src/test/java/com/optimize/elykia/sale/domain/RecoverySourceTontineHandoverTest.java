package com.optimize.elykia.sale.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

class RecoverySourceTontineHandoverTest {

    @Test
    void tontineHandoverDoesNotPublishASecondCashReportLine() {
        assertFalse(RecoverySource.INITIAL_SALE.publishesCollectionEventImmediately());
        assertFalse(RecoverySource.INITIAL_SALE.publishesCommercialDailyReport(false));
    }
}
