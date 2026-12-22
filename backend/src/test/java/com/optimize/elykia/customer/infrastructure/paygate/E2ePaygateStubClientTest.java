package com.optimize.elykia.customer.infrastructure.paygate;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class E2ePaygateStubClientTest {

    @Test
    void quotesInitiatesAndUpdatesStubPaymentsDeterministically() {
        ElykiaPaygateProperties props = new ElykiaPaygateProperties();
        props.setEnabled(true);
        props.setBaseUrl("http://localhost:1");
        props.setCallbackSecret("secret");

        E2ePaygateStubClient client = new E2ePaygateStubClient(props);
        assertTrue(client.isEnabled());

        var quote = client.quote("TMONEY", 10_000L);
        assertEquals(200L, quote.gatewayFee());
        assertEquals(10_200L, quote.amountCharged());

        var view = client.initiate("MR-001", "TMONEY", "90112233", 10_000L, "Test");
        assertNotNull(view.paymentId());
        assertEquals("PENDING", view.status());
        assertEquals(1, client.listPayments().size());

        var updated = client.updateStatus(view.paymentId(), "SUCCESS", "OP-999").orElseThrow();
        assertEquals("SUCCESS", updated.status());
        assertEquals("OP-999", client.status(view.paymentId()).operatorReference());

        client.clear();
        assertTrue(client.listPayments().isEmpty());
    }
}
