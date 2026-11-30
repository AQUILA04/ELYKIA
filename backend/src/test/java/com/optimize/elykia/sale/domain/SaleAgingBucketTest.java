package com.optimize.elykia.sale.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaleAgingBucketTest {

    private final LocalDate today = LocalDate.of(2026, 11, 30);

    @Test
    void bucketsMatchTheAgingBounds() {
        assertEquals(SaleAgingBucket.CURRENT, SaleAgingBucket.of(null, today));
        assertEquals(SaleAgingBucket.CURRENT, SaleAgingBucket.of(today, today));
        assertEquals(SaleAgingBucket.DAYS_1_7, SaleAgingBucket.of(today.minusDays(7), today));
        assertEquals(SaleAgingBucket.DAYS_8_30, SaleAgingBucket.of(today.minusDays(8), today));
        assertEquals(SaleAgingBucket.DAYS_31_90, SaleAgingBucket.of(today.minusDays(31), today));
        assertEquals(SaleAgingBucket.DAYS_OVER_90, SaleAgingBucket.of(today.minusDays(91), today));
    }

    @Test
    void par30StartsAfterThirtyDays() {
        assertFalse(SaleAgingBucket.DAYS_8_30.countsInPar30());
        assertTrue(SaleAgingBucket.DAYS_31_90.countsInPar30());
        assertTrue(SaleAgingBucket.DAYS_OVER_90.countsInPar30());
    }
}
