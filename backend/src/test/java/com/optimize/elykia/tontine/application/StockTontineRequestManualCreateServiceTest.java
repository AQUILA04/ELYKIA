package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StockTontineRequestManualCreateServiceTest {

    @Test
    void blankClientRequestIdIsIgnored() {
        assertNull(StockTontineRequestManualCreateService.normalizeClientRequestId("  "));
        assertEquals("abc", StockTontineRequestManualCreateService.normalizeClientRequestId(" abc "));
    }

    @Test
    void oversizedClientRequestIdIsRejected() {
        String tooLong = "x".repeat(65);
        assertThrows(CustomValidationException.class,
                () -> StockTontineRequestManualCreateService.normalizeClientRequestId(tooLong));
    }
}
