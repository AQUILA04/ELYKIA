package com.optimize.elykia.sale.application;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SaleSyncFailureTextsTest {

    @Test
    void readsTheReferenceAndTheMessageReturnedToThePhone() {
        byte[] request = "{\"reference\":\"CSH-1\",\"clientId\":3}".getBytes(StandardCharsets.UTF_8);
        byte[] response = "{\"status\":\"BAD_REQUEST\",\"message\":\"Stock insuffisant\"}".getBytes(StandardCharsets.UTF_8);

        assertEquals("CSH-1", SaleSyncFailureTexts.reference(request));
        assertEquals("Stock insuffisant", SaleSyncFailureTexts.message(response));
    }

    @Test
    void missingMessageDoesNotInventASaleReference() {
        assertEquals("Requête refusée", SaleSyncFailureTexts.message(new byte[0]));
        assertNull(SaleSyncFailureTexts.reference(null));
    }
}
